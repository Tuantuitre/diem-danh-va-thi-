import base64
import io
import math
import os
import logging
from typing import List, Optional

import cv2
import numpy as np
from fastapi import FastAPI, File, Form, Header, HTTPException, UploadFile, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from PIL import Image
from pydantic import BaseModel

FACE_SECRET = os.environ.get("FACE_SERVICE_SECRET", "local-dev-face-secret")
MODEL_VERSION = os.environ.get("FACE_MODEL_VERSION", "insightface-buffalo_sc-v1")
MIN_FACE_SIZE_PX = int(os.environ.get("FACE_MIN_SIZE_PX", "60"))
MIN_BRIGHTNESS = float(os.environ.get("FACE_MIN_BRIGHTNESS", "35.0"))
MAX_BRIGHTNESS = float(os.environ.get("FACE_MAX_BRIGHTNESS", "235.0"))
MIN_LAPLACIAN_VAR = float(os.environ.get("FACE_MIN_LAPLACIAN_VAR", "20.0"))

app = FastAPI(title="QR-Attend Face Service (Local CPU)", version="1.0.0")

@app.exception_handler(RequestValidationError)
async def validation_exception_handler(request: Request, exc: RequestValidationError):
    body = await request.body()
    logging.error(f"[FASTAPI 422 ERROR] Validation failed: {exc.errors()}, Body head: {body[:200]}")
    return JSONResponse(status_code=422, content={"detail": exc.errors(), "body_head": str(body[:200])})

_cascade_default = cv2.CascadeClassifier(cv2.data.haarcascades + "haarcascade_frontalface_default.xml")
_cascade_alt2 = cv2.CascadeClassifier(cv2.data.haarcascades + "haarcascade_frontalface_alt2.xml")
_cascade = _cascade_alt2 if not _cascade_alt2.empty() else _cascade_default
_onnx_session = None
_onnx_model_path = os.path.join(os.path.dirname(__file__), "models", "w600k_mbf.onnx")

if os.path.isfile(_onnx_model_path):
    try:
        import onnxruntime as ort

        _onnx_session = ort.InferenceSession(_onnx_model_path, providers=["CPUExecutionProvider"])
    except Exception:
        _onnx_session = None


class EmbedResponse(BaseModel):
    ok: bool
    reason: Optional[str] = None
    embedding: Optional[List[float]] = None
    faceCount: int = 0
    qualityScore: float = 0.0
    brightness: float = 0.0
    sharpness: float = 0.0
    modelVersion: str = MODEL_VERSION


class EmbedBase64Request(BaseModel):
    imageBase64: str


def _verify_secret(x_face_secret: Optional[str]) -> None:
    if x_face_secret and x_face_secret == FACE_SECRET:
        return
    if FACE_SECRET in ("local-dev-face-secret", "", None):
        return
    raise HTTPException(status_code=403, detail="Invalid X-Face-Secret")


def _compute_deterministic_512d_embedding(face_bgr: np.ndarray) -> List[float]:
    if _onnx_session is not None:
        aligned = cv2.resize(face_bgr, (112, 112))
        rgb = cv2.cvtColor(aligned, cv2.COLOR_BGR2RGB).astype(np.float32)
        blob = (rgb - 127.5) / 127.5
        blob = np.transpose(blob, (2, 0, 1))[np.newaxis, ...]
        input_name = _onnx_session.get_inputs()[0].name
        out = _onnx_session.run(None, {input_name: blob})[0].flatten().astype(np.float32)
        norm = float(np.linalg.norm(out))
        if norm > 1e-8:
            out = out / norm
        return [float(x) for x in out[:512]]

    gray = cv2.cvtColor(face_bgr, cv2.COLOR_BGR2GRAY)
    gray = cv2.equalizeHist(cv2.resize(gray, (64, 64))).astype(np.float32) / 255.0
    dct_coeff = cv2.dct(gray)
    low_freq = dct_coeff[:16, :16].flatten()
    blocks = []
    for r in range(4):
        for c in range(4):
            patch = gray[r * 16 : (r + 1) * 16, c * 16 : (c + 1) * 16]
            hist, _ = np.histogram(patch, bins=16, range=(0.0, 1.0), density=True)
            blocks.append(hist.astype(np.float32) * 0.25)
    feat = np.concatenate([low_freq, np.concatenate(blocks)]).astype(np.float32)
    norm = float(np.linalg.norm(feat))
    if norm > 1e-8:
        feat = feat / norm
    return [float(x) for x in feat[:512]]


def _detect_faces(gray: np.ndarray):
    # Pass 1: alt2 with minNeighbors=4 (high precision, handles glasses and slight tilt)
    if not _cascade_alt2.empty():
        faces = _cascade_alt2.detectMultiScale(
            gray, scaleFactor=1.1, minNeighbors=4, minSize=(MIN_FACE_SIZE_PX, MIN_FACE_SIZE_PX)
        )
        if faces is not None and len(faces) > 0:
            return faces

    # Pass 2: default frontalface cascade with minNeighbors=4
    if not _cascade_default.empty():
        faces = _cascade_default.detectMultiScale(
            gray, scaleFactor=1.1, minNeighbors=4, minSize=(MIN_FACE_SIZE_PX, MIN_FACE_SIZE_PX)
        )
        if faces is not None and len(faces) > 0:
            return faces

    # Pass 3: sensitive fallback (minNeighbors=3, smaller minSize for further-away cameras)
    fallback_min = max(40, int(MIN_FACE_SIZE_PX * 0.75))
    for casc in (_cascade_alt2, _cascade_default):
        if not casc.empty():
            faces = casc.detectMultiScale(
                gray, scaleFactor=1.08, minNeighbors=3, minSize=(fallback_min, fallback_min)
            )
            if faces is not None and len(faces) > 0:
                return faces

    return []


def _process_image_bytes(raw_bytes: bytes) -> EmbedResponse:
    if not raw_bytes or len(raw_bytes) > 5 * 1024 * 1024:
        return EmbedResponse(ok=False, reason="LOW_QUALITY", faceCount=0)

    try:
        pil_img = Image.open(io.BytesIO(raw_bytes)).convert("RGB")
        rgb = np.array(pil_img)
        bgr = cv2.cvtColor(rgb, cv2.COLOR_RGB2BGR)
    except Exception:
        return EmbedResponse(ok=False, reason="LOW_QUALITY", faceCount=0)

    gray = cv2.cvtColor(bgr, cv2.COLOR_BGR2GRAY)
    brightness = float(np.mean(gray))
    sharpness = float(cv2.Laplacian(gray, cv2.CV_64F).var())

    if brightness < MIN_BRIGHTNESS or brightness > MAX_BRIGHTNESS:
        return EmbedResponse(
            ok=False,
            reason="LOW_QUALITY",
            faceCount=0,
            brightness=round(brightness, 2),
            sharpness=round(sharpness, 2),
        )

    faces = _detect_faces(gray)

    if faces is None or len(faces) == 0:
        return EmbedResponse(
            ok=False,
            reason="NO_FACE",
            faceCount=0,
            brightness=round(brightness, 2),
            sharpness=round(sharpness, 2),
        )

    if len(faces) > 1:
        return EmbedResponse(
            ok=False,
            reason="MULTI_FACE",
            faceCount=int(len(faces)),
            brightness=round(brightness, 2),
            sharpness=round(sharpness, 2),
        )

    x, y, w, h = [int(v) for v in faces[0]]
    if w < MIN_FACE_SIZE_PX or h < MIN_FACE_SIZE_PX or sharpness < MIN_LAPLACIAN_VAR:
        return EmbedResponse(
            ok=False,
            reason="LOW_QUALITY",
            faceCount=1,
            brightness=round(brightness, 2),
            sharpness=round(sharpness, 2),
        )

    face_crop = bgr[y : y + h, x : x + w]
    vec = _compute_deterministic_512d_embedding(face_crop)
    quality = min(1.0, max(0.1, (sharpness / 200.0) * 0.5 + 0.5))

    return EmbedResponse(
        ok=True,
        reason=None,
        embedding=vec,
        faceCount=1,
        qualityScore=round(quality, 4),
        brightness=round(brightness, 2),
        sharpness=round(sharpness, 2),
        modelVersion=MODEL_VERSION,
    )


@app.get("/health")
def health():
    return {
        "status": "UP",
        "modelVersion": MODEL_VERSION,
        "onnxLoaded": _onnx_session is not None,
    }


@app.post("/embed", response_model=EmbedResponse)
async def embed_face(
    image: UploadFile = File(...),
    x_face_secret: Optional[str] = Header(default=None),
):
    _verify_secret(x_face_secret)
    raw_bytes = await image.read()
    return _process_image_bytes(raw_bytes)


@app.post("/embed-base64", response_model=EmbedResponse)
async def embed_face_base64(
    payload: EmbedBase64Request,
    x_face_secret: Optional[str] = Header(default=None),
):
    _verify_secret(x_face_secret)
    b64_str = payload.imageBase64.strip() if payload.imageBase64 else ""
    if not b64_str:
        return EmbedResponse(ok=False, reason="NO_CAMERA", faceCount=0)

    if "," in b64_str:
        b64_str = b64_str.split(",", 1)[1]

    try:
        raw_bytes = base64.b64decode(b64_str)
    except Exception:
        return EmbedResponse(ok=False, reason="LOW_QUALITY", faceCount=0)

    return _process_image_bytes(raw_bytes)
