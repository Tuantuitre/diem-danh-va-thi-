# UI STYLE PROMPT — QR Attend & Exam
### Phong cách giao diện: **Fiori (dashboard gradient)** × **Star Admin**

> File này là **nguồn sự thật duy nhất về diện mạo** (màu, viền, nút, bảng, form, thẻ, biểu đồ, animation…) của toàn bộ website.
> Đặt vào dự án thành `docs/10-ui-style-guide.md` (xem §14). Ảnh tham khảo nằm ở `reference/`.
> Phạm vi: **chỉ nói về giao diện**. Cấu trúc route, store, realtime, hành vi → vẫn theo `docs/06-frontend-design.md`. Hai file mâu thuẫn về **animation** → `docs/06 §7` thắng; mâu thuẫn về **màu/hình dạng** → file này thắng.

---

## 0. Prompt dán cho AI agent / người làm UI

```
Đọc docs/10-ui-style-guide.md (UI_STYLE_PROMPT.md) và xem 2 ảnh trong reference/ trước khi viết hoặc sửa
bất kỳ file .vue / .scss nào.

Quy tắc:
1. Chỉ dùng design token ở §2 (CSS variables). KHÔNG hard-code mã màu, px bo góc, đổ bóng trong component.
2. Dùng đúng component ở §5; màn nào cần thành phần chưa có thì tạo component dùng chung trong
   frontend/src/components/ theo đúng spec, không viết CSS riêng lẻ cho từng màn.
3. Nền tảng là Element Plus: ghi đè bằng biến CSS (§6), không fork, không thêm thư viện UI/icon khác.
4. Mỗi view phải có đủ loading (skeleton) · empty · error (§5.17) và tuân thủ §9 (animation), §11 (truy cập).
5. Trang sinh viên (/a/:token, /e/:token, /result) làm mobile-first theo §4.3 và §10.
6. Xong mỗi màn: tự chạy checklist §13, ghi 1 dòng vào CHANGELOG (loại Changed/Added, ghi "UI").
```

---

## 1. Hai phong cách tham chiếu & cách kết hợp

| | **Ảnh 1 — "Fiori" (dashboard gradient)** | **Ảnh 2 — "Star Admin"** |
|---|---|---|
| File | `reference/fiori-gradient-dashboard.png` | `reference/star-admin-dashboard.png` |
| Cảm giác | Hiện đại, nhiều dữ liệu, thẻ KPI **gradient** nhiều màu, nền xám nhạt | Sạch, thoáng, **sidebar trắng**, thanh trên **gradient xanh ngọc → xanh dương**, số liệu lớn |
| Font gốc | Roboto | Poppins (xem lưu ý font ở §3) |

> Ghi chú: "Fiori" ở đây là **phong cách trong ảnh 1** (bản dashboard gradient), không phải bộ SAP Fiori chính thức.

### 1.1 Lấy gì từ đâu

| Thành phần | Lấy từ | Áp dụng trong dự án |
|---|---|---|
| Khung trang: sidebar trắng bên trái + hồ sơ người dùng + chấm online | Star Admin | `TeacherLayout`, `AdminLayout` |
| Thanh trên (topbar) gradient xanh ngọc → xanh dương, có tab, chuông, avatar | Star Admin | Topbar mọi layout |
| Nút lớn **xanh lá** đầu sidebar ("New Project") | Star Admin | Nút "＋ Tạo mới" (dropdown: *Tạo buổi điểm danh*, *Tạo bài thi*, *Thêm sinh viên*) |
| Thẻ KPI **gradient** (nhãn trái nhỏ, số lớn bên phải) | Fiori | Đếm Có mặt/Muộn/Ngoài phạm vi, Đã vào/Đang làm/Đã nộp |
| Thẻ KPI **icon vuông màu** + số lớn + dòng chú thích nhỏ | Star Admin | Dashboard, tổng hợp lớp học phần |
| Thẻ KPI **tối** (số vàng) | Fiori | Nhấn mạnh 1 số quan trọng/trang (vd. Vi phạm) |
| Page header: **vạch dọc màu bên trái** + tiêu đề + mô tả + tab ngang | Fiori | `PageHeader` mọi trang teacher/admin |
| Card header: icon nhỏ + tiêu đề + tab dạng gạch chân (*Last / Current*) | Fiori | Mọi `Card` có dữ liệu |
| Tab dạng **viên thuốc** (pill) tím | Fiori | Chuyển nhanh chế độ xem trong card |
| **Hero card** nền trời xanh nhạt + số lớn (thẻ thời tiết) | Star Admin | Dashboard: "Hôm nay"; bảng đồng hồ phòng thi |
| Số lớn **font mảnh** (+45.2%) kèm nhãn nhỏ phía trên | Star Admin | Tỷ lệ chuyên cần, điểm trung bình |
| Danh sách **avatar tròn + tên + vai trò + giá trị + mũi tên ▲▼** | Fiori | Top SV, danh sách vào phòng/giám sát |
| Thanh tiến độ có **% lớn + nhãn** (63% Generated Leads) | Fiori | Tiến độ làm bài, tỷ lệ có mặt, hoàn thành chấm |
| Biểu đồ cột 2 lớp xanh đậm/nhạt, biểu đồ vùng vàng | Fiori | Dashboard (ECharts) |
| Bảng phẳng, hàng thoáng, nhãn trạng thái dạng viên thuốc | cả hai | `DataTable` |

### 1.2 Nguyên tắc tổng quát (tóm gọn)
1. **Nền xám nhạt – thẻ trắng nổi nhẹ**; màu đậm chỉ dùng ở: topbar, thẻ KPI gradient, nút chính, trạng thái.
2. **Mỗi màn tối đa 1 nút xanh lá (CTA) trong vùng nội dung**; hành động phụ dùng nút viền / chữ. (Nút "＋ Tạo mới" cố định ở sidebar thuộc khung trang, không tính vào giới hạn này.)
3. Gradient **chỉ** dùng ở: topbar, thẻ KPI, hero card, nền màn chiếu, header trang SV. **Không** gradient trên bảng, form, dialog.
4. Số liệu luôn là nhân vật chính: to, đậm/mảnh rõ, `tabular-nums`, nhãn nhỏ xám.
5. Khoảng trắng rộng rãi (card padding 20, gap 20); bo góc vừa (6–8 px), **không** bo tròn quá đà ngoại trừ pill/avatar.

---

## 2. Design tokens (bắt buộc dùng)

Tạo `frontend/src/styles/tokens.scss` (nhập ở `main.ts` trước Element Plus). Màu lấy từ **ảnh tham khảo** (đã đo bằng công cụ lấy màu, làm tròn); đã **đậm hơn nhẹ** ở thẻ gradient để chữ trắng đọc được (≥ 3:1 cho chữ lớn).

```scss
:root {
  /* ===== Brand ===== */
  --c-primary:        #4499E7;   /* xanh dương — cuối topbar Star Admin */
  --c-primary-600:    #367AB9;   /* hover/active */
  --c-primary-soft:   #ECF4FD;   /* nền nhạt, hàng hover, highlight dòng mới */
  --c-teal:           #14BFCB;   /* đầu topbar */
  --c-cyan:           #2AA9E0;   /* giữa topbar */
  --c-violet:         #764EA7;   /* cuối header Fiori */
  --c-indigo:         #667BE8;   /* đầu header Fiori, thanh tiến độ xanh tím */

  /* ===== Semantic ===== */
  --c-success:        #4CBF88;   --c-success-600: #2FA866;  --c-success-soft: #E6F7EE;
  --c-warning:        #F5B82E;   --c-warning-600: #D99A0B;  --c-warning-soft: #FFF6DD;
  --c-danger:         #CC3761;   --c-danger-600:  #B02A4F;  --c-danger-soft:  #FDECEF;
  --c-orange:         #FF8A3D;   --c-orange-soft: #FFF0E5;           /* "Ngoài phạm vi", HOLD */
  --c-info:           #34BCEE;   --c-info-soft:   #E6F6FD;

  /* ===== Neutral ===== */
  --c-bg:             #F4F6FA;   /* nền trang */
  --c-surface:        #FFFFFF;   /* thẻ, sidebar, dialog */
  --c-surface-2:      #F7F9FC;   /* header bảng, ô input disabled */
  --c-border:         #E6E9F0;   /* viền thẻ/bảng */
  --c-border-strong:  #D5DAE5;   /* viền input */
  --c-divider:        #EEF0F5;
  --c-text:           #2B2F3A;   /* chữ chính */
  --c-text-2:         #6B7280;   /* chữ phụ, nhãn */
  --c-text-3:         #9AA3B2;   /* placeholder, chú thích */
  --c-dark:           #363940;   /* thẻ KPI tối */
  --c-on-dark-accent: #F5B82E;   /* số vàng trên nền tối */

  /* ===== Gradient ===== */
  --g-topbar:   linear-gradient(90deg, #14BFCB 0%, #2AA9E0 50%, #4499E7 100%);  /* Star Admin */
  --g-hero:     linear-gradient(90deg, #667BE8 0%, #764EA7 100%);               /* Fiori: header/login/màn chiếu/header SV */
  --g-kpi-violet: linear-gradient(90deg, #D66BC0 0%, #9B5DE5 100%);             /* Total Orders */
  --g-kpi-cyan:   linear-gradient(90deg, #3BC8FE 0%, #1F9AD8 100%);             /* Clients */
  --g-kpi-green:  linear-gradient(90deg, #53BD72 0%, #2FA866 100%);             /* Followers */
  --g-kpi-blue:   linear-gradient(90deg, #667BE8 0%, #4499E7 100%);
  --g-kpi-orange: linear-gradient(90deg, #FFAF4D 0%, #E8742A 100%);
  --g-kpi-red:    linear-gradient(90deg, #E8587A 0%, #CC3761 100%);
  --g-sky:        linear-gradient(180deg, #EAF6FF 0%, #BBE7FC 100%);            /* hero card Star Admin */

  /* ===== Biểu đồ ===== */
  --chart-1: #667BE8; --chart-2: #3BC8FE; --chart-3: #4CBF88;
  --chart-4: #F5B82E; --chart-5: #CC3761; --chart-6: #764EA7;
  --chart-bar-dark:  #6F8FC5;    /* lớp đậm của cột 2 lớp */
  --chart-bar-light: #D6EEFA;    /* lớp nhạt */
  --chart-grid: #EEF0F5;

  /* ===== Bo góc ===== */
  --r-xs: 4px;  --r-sm: 6px;  --r-md: 8px;  --r-lg: 12px;  --r-xl: 16px;  --r-pill: 999px;

  /* ===== Đổ bóng ===== */
  --sh-card:   0 2px 12px rgba(40, 50, 80, .06);
  --sh-hover:  0 6px 20px rgba(40, 50, 80, .10);
  --sh-pop:    0 8px 28px rgba(20, 30, 60, .14);     /* dropdown, popover */
  --sh-dialog: 0 16px 48px rgba(20, 30, 60, .20);
  --ring:      0 0 0 3px rgba(68, 153, 231, .25);    /* focus */

  /* ===== Khoảng cách (lưới 4 px) ===== */
  --s-1: 4px; --s-2: 8px; --s-3: 12px; --s-4: 16px; --s-5: 20px; --s-6: 24px; --s-8: 32px; --s-10: 40px;

  /* ===== Layout ===== */
  --sidebar-w: 240px;  --sidebar-w-collapsed: 72px;  --topbar-h: 60px;  --content-max: 1440px;

  /* ===== Font ===== */
  --font-head: "Be Vietnam Pro", "Roboto", system-ui, -apple-system, "Segoe UI", sans-serif;
  --font-body: "Roboto", system-ui, -apple-system, "Segoe UI", sans-serif;
  --font-mono: "Roboto Mono", ui-monospace, Consolas, monospace;

  /* ===== Chuyển động (khớp docs/06 §7) ===== */
  --ease: cubic-bezier(.2, .8, .2, 1);
  --dur-fast: 150ms; --dur: 200ms; --dur-slow: 300ms;

  /* ===== z-index ===== */
  --z-topbar: 100; --z-sidebar: 110; --z-dropdown: 1000; --z-dialog: 2000; --z-toast: 3000;
}
```

**Quy tắc dùng token**
- Component chỉ tham chiếu `var(--…)`. Cần màu mới → thêm token ở file này, **không** viết mã hex trong `.vue`.
- Trạng thái nghiệp vụ → màu: chỉ qua bảng §8, không tự chọn.

---

## 3. Chữ (Typography)

> ⚠️ **Poppins (font gốc của Star Admin) không có đủ dấu tiếng Việt** → **cấm dùng Poppins**. Dùng **Be Vietnam Pro** (dáng hình học gần Poppins, hỗ trợ tiếng Việt) cho tiêu đề/số, và **Roboto** (như Fiori) cho nội dung/bảng.
> Mạng LAN có thể **không có internet** → **cài font cục bộ** bằng `@fontsource/be-vietnam-pro` và `@fontsource/roboto` (nhập đúng subset `vietnamese` + `latin`), **cấm** link Google Fonts/CDN. Ghi thêm 2 gói này vào `ARCHITECTURE.md` mục *Quyết định*.

| Vai trò | Font | Cỡ / dòng | Đậm | Dùng cho |
|---|---|---|---|---|
| `display` | head | 40 / 48 | 300 | Số hero (+45.2%, điểm), mã 6 số trên màn chiếu 64 px |
| `kpi` | head | 28 / 32 | 600 | Số trong thẻ KPI |
| `h1` | head | 22 / 30 | 600 | Tiêu đề trang |
| `h2` | head | 16 / 24 | 600 | Tiêu đề card |
| `h3` | head | 14 / 22 | 600 | Tiêu đề nhóm, nhãn đậm |
| `body` | body | 14 / 22 | 400 | Nội dung chung |
| `small` | body | 13 / 20 | 400–500 | Nhãn form, header bảng, chú thích |
| `caption` | body | 12 / 16 | 400 | Ghi chú nhỏ, thời gian |

- Mọi con số (đồng hồ, đếm, điểm, bảng) dùng `font-variant-numeric: tabular-nums`.
- **Không** viết HOA toàn bộ nhãn/tiêu đề bảng (dấu tiếng Việt khó đọc); chỉ hoa chữ cái đầu câu.
- Màu chữ: chính `--c-text`, phụ `--c-text-2`, mờ `--c-text-3`; liên kết `--c-primary` (hover gạch chân).
- Trang sinh viên: cỡ gốc **16 px** (tránh iOS tự zoom khi focus ô nhập).

---

## 4. Khung trang (Layout shells)

### 4.1 `TeacherLayout` (và `AdminLayout` — cùng khung, menu ít hơn)

```
┌────────────┬─────────────────────────────────────────────────────────────┐
│ ★ QR Attend│ TOPBAR 60px — nền --g-topbar, chữ/icon trắng                   │
│   & Exam   │ [≡] Breadcrumb · tab nhanh        [🔍 Tìm…] [🔔 2] [Avatar ▾] │
├────────────┼─────────────────────────────────────────────────────────────┤
│ (avatar 44)│ ▌PageHeader  Tiêu đề trang (h1) + mô tả 13px --c-text-2       │
│ Nguyễn A   │ ▌(vạch trái 4px --c-violet)   [Nút phụ] [★ Nút] [＋ CTA xanh] │
│ @giangvien●│   Tab ngang: Tổng quan · Danh sách · …  (gạch chân primary)   │
│ [＋ Tạo mới]│ ───────────────────────────────────────────────────────────  │
│────────────│  NỀN --c-bg, padding 24, tối đa --content-max                 │
│ ▣ Dashboard│  ┌─KPI─┐┌─KPI─┐┌─KPI─┐┌─KPI─┐   (lưới 4 cột, gap 20)         │
│ ▣ Danh mục │  ┌──── Card ───────────┐┌──── Card ───────────┐             │
│ ▣ Điểm danh│  │ icon + tiêu đề  tabs││                     │             │
│ ▣ Bài thi  │  └─────────────────────┘└─────────────────────┘             │
│ ▣ Lịch sử  │                                                               │
└────────────┴─────────────────────────────────────────────────────────────┘
```

**Sidebar** (nền trắng, viền phải 1px `--c-border`, rộng 240 / thu gọn 72)
- Đầu: logo + tên hệ thống (h2). Dưới: **khối hồ sơ** — avatar tròn 44 px, tên (h3), `@vai_trò` (caption), chấm online 8 px `--c-success`.
- Ngay dưới hồ sơ: **nút xanh lá full-width "＋ Tạo mới"** (cao 40, bo `--r-xs`, icon `＋` trái) mở dropdown nhanh: *Tạo buổi điểm danh · Tạo bài thi · Thêm sinh viên*. Luôn hiện, không đổi theo màn, không tính vào giới hạn 1 CTA/màn.
- Mục menu: cao 44, icon 18 px + nhãn 14 px, màu `--c-text-2`. **Hover**: nền `--c-primary-soft`. **Active**: chữ + icon `--c-primary`, nền `--c-primary-soft`, vạch trái 3 px `--c-primary`. Nhóm con thụt 16 px, có mũi tên xoay 90° khi mở (200 ms).
- ≤ 1024 px: sidebar thành **drawer** trượt từ trái, có lớp phủ mờ; nút `≡` ở topbar mở/đóng.

**Topbar**: chữ & icon trắng, 14 px/600 + `text-shadow: 0 1px 2px rgba(0,0,0,.18)`; tab hiện tại có nền `rgba(255,255,255,.18)` bo `--r-sm`. Chuông có huy hiệu đỏ tròn 16 px. Ô tìm kiếm dạng pill nền `rgba(255,255,255,.18)`, placeholder trắng 70%. *Không đặt thông tin quan trọng/cảnh báo duy nhất trên topbar* (tương phản chữ trắng trên gradient sáng thấp hơn).

**Menu**
- TEACHER: Dashboard · Danh mục (Khoa, Lớp, Môn, Sinh viên, Lớp học phần) · Điểm danh · Bài thi · Lịch sử.
- ADMIN: Tài khoản (chỉ 1 mục) — vẫn dùng đủ khung để đồng bộ giao diện.

### 4.2 `PageHeader`
Nền trắng, padding 16 24, viền dưới 1px `--c-border`. **Vạch dọc trái 4px `--c-violet`** cao bằng khối tiêu đề (đúng ảnh Fiori). Trái: `h1` + mô tả (`small`, `--c-text-2`). Phải: nhóm nút (nút phụ → nút icon tối → **CTA xanh**). Dưới cùng: tab ngang (§5.8). Sticky dưới topbar khi cuộn, đổ bóng nhẹ khi dính.

### 4.3 `PublicLayout` (sinh viên — mobile-first)
```
┌──────────────────────────┐  rộng tối đa 480 (căn giữa trên máy tính), nền --c-bg
│ Header 56px --g-hero     │  logo nhỏ + tên môn/buổi (trắng), không sidebar
├──────────────────────────┤
│ Card thông tin buổi/bài  │  thẻ trắng bo --r-lg, padding 20
│ (môn · lớp · giờ · GV)   │
│ ┌ Input MSSV ──────────┐ │  cao 48, font 16
│ └ Input Họ tên ────────┘ │
│  …nội dung…              │
├──────────────────────────┤
│ [   ĐIỂM DANH   ] 52px   │  thanh hành động dính đáy (safe-area-inset-bottom)
└──────────────────────────┘
```
- Cỡ chạm tối thiểu **44 × 44 px**; nút chính cao 52, full-width; khoảng cách giữa 2 nút ≥ 12.
- Không dùng hover làm thông tin duy nhất. Không bảng rộng → dùng danh sách thẻ xếp dọc.
- Màn kết quả (`Done`, cảnh báo): icon tròn 72 px trên nền soft cùng tông, tiêu đề `h1`, mô tả, nút phụ *Thử lại* (xem §7).

### 4.4 Chế độ chiếu `/attendance/:id/present`
- Nền toàn màn `--g-hero`. Ở giữa **QrCard lớn**: cạnh QR = `min(70vh, 70vw)`, nền trắng, padding 24, bo `--r-xl`, vùng yên tĩnh (quiet zone) ≥ 4 module.
- Dưới QR: **mã 6 số** `display` 64 px, `letter-spacing: .3em`, chữ trắng; chú thích "chưa dùng nhập" 16 px trắng 70%.
- Dải 4–5 **thẻ đếm** (Có mặt · Muộn · Ngoài phạm vi · Chờ xác nhận · Chưa quét) dạng kính mờ `rgba(255,255,255,.16)` + `backdrop-filter: blur(6px)`, số 40 px/600 trắng, `CountUp`.
- Nút thoát nhỏ ở góc, ẩn sau 3 s không di chuột. Không dùng animation nặng.

---

## 5. Component chi tiết

### 5.1 Nút (Button)
Chữ 14 px/500, **không viết hoa**, `border-radius: var(--r-sm)` (CTA sidebar: `--r-xs`), chuyển trạng thái `var(--dur-fast) var(--ease)`.

| Biến thể | Nền | Chữ | Viền | Dùng cho |
|---|---|---|---|---|
| **CTA** (xanh lá) | `--c-success` → hover `--c-success-600` | trắng | không | *Mở điểm danh*, *Bắt đầu thi*, *Chốt điểm*, *Thêm…* (**≤ 1 / vùng nội dung**; nút "Tạo mới" ở sidebar không tính) |
| **Primary** | `--c-primary` → hover `--c-primary-600` | trắng | không | Lưu, Xác nhận, Hoàn thành |
| **Gradient** | `--g-topbar` | trắng | không | Nút nổi bật trong hero card, nút *Vào chế độ thi* |
| **Outline** | trắng | `--c-primary` | 1px `--c-primary` | Hành động phụ (Xuất file, Lọc) |
| **Ghost / Text** | trong suốt | `--c-text-2` → hover `--c-primary` | không | Huỷ, Quay lại, hành động trong bảng |
| **Danger** | `--c-danger` → hover `--c-danger-600` | trắng | không | Xoá, Ép nộp, Từ chối |
| **Danger-outline** | trắng | `--c-danger` | 1px `--c-danger` | Xoá nhẹ trong hàng |
| **Dark icon** | `#4A4F5A` | trắng | không | Nút icon ★/⚙ cạnh tiêu đề (như nút ★ ảnh Fiori) |
| **Icon-only** | trong suốt | `--c-text-2` | không, hover nền `--c-primary-soft` | Sửa/Xoá/Xem trong bảng, khung 36 × 36 |

Kích thước: `sm` 32 · `md` 40 (mặc định) · `lg` 48 (trang SV: 52). Icon 16 px, cách chữ 8 px.
Trạng thái: **hover** tối hơn ~6% + `translateY(-1px)` + `--sh-hover` (chỉ CTA/Primary/Gradient); **active** `scale(.98)`; **focus-visible** `--ring`; **disabled** `opacity .5`, `cursor: not-allowed`, không hiệu ứng; **loading** hiện spinner 14 px thay icon, **giữ nguyên độ rộng**, khoá bấm.
Nhóm nút: gap 8; nút huỷ bên trái nút xác nhận; nút nguy hiểm không đứng cạnh CTA mà không có khoảng cách ≥ 12.

### 5.2 Form
- **Nhãn** phía trên ô, `small`/500 `--c-text`; dấu `*` đỏ `--c-danger` cho bắt buộc; chú thích `caption` `--c-text-3` dưới ô.
- **Input / Select / DatePicker**: cao 40 (SV: 48), viền 1px `--c-border-strong`, bo `--r-sm`, nền trắng, padding ngang 12. Hover: viền `--c-primary` 60%. **Focus**: viền `--c-primary` + `--ring`. **Lỗi**: viền `--c-danger`, thông báo 12 px `--c-danger` kèm icon tròn, rung ngang 4 px / 200 ms (tắt khi reduced-motion). **Disabled**: nền `--c-surface-2`, chữ `--c-text-3`.
- **Ô tìm kiếm**: pill (`--r-pill`), icon kính lúp trái, nút xoá `×` phải.
- **Checkbox/Radio**: 18 px, chọn = nền `--c-primary`, dấu tick trắng vẽ bằng `stroke-dashoffset` 150 ms.
- **Switch**: rộng 40 cao 22, bật = `--c-success`; công tắc nguy hiểm (tắt `geo_required`) → mở `ConfirmDialog`.
- **Textarea**: tối thiểu 3 dòng, `resize: vertical`, đếm ký tự khi có giới hạn.
- Bố cục: 1 cột trong dialog; 2 cột (≥ 768) trong trang; nút hành động ở chân form, căn phải.
- Validate hiện **ngay khi rời ô** (blur) và khi gửi; thông báo tiếng Việt thân thiện ("Vui lòng nhập MSSV", không "required").
- Ô nhập MSSV: `inputmode="numeric"` nếu MSSV toàn số; tự `trim`.

### 5.3 Thẻ (Card)
Nền `--c-surface`, bo `--r-md`, viền 1px `--c-divider`, `--sh-card`; hover (chỉ thẻ bấm được) `--sh-hover` + `translateY(-2px)`.
**Card header** (cao 52, padding ngang 20, viền dưới 1px `--c-divider`): **icon nhỏ** 28 × 28 nền `--c-primary-soft` bo `--r-sm` + `h2` + (phải) tab gạch chân hoặc nút icon. Body padding 20. Footer (nếu có) nền `--c-surface-2`, padding 12 20.

### 5.4 Thẻ KPI (`StatCard`) — 4 biến thể

**a) `gradient` (Fiori)** — cao 72, bo `--r-xs`, nền `--g-kpi-*`, chữ trắng.
Trái: nhãn `small`/600 + dòng phụ `caption` (trắng 85%). Phải: số `kpi` 28/600 (hoặc kèm đơn vị `$`/`%` nhỏ 16). Chữ nhỏ trên gradient **luôn ≥ 13 px & ≥ 500**; số lớn ≥ 24 px.
Gán màu theo ý nghĩa: Có mặt = `kpi-green` · Muộn = `kpi-orange` · Ngoài phạm vi = `kpi-red` · Chờ xác nhận = `kpi-violet` · Chưa quét = `kpi-cyan`.

**b) `icon` (Star Admin)** — nền trắng, bo `--r-md`, `--sh-card`, padding 20.
Trái: **ô icon vuông 48 × 48** bo `--r-sm`, nền màu đặc (đỏ `--c-danger` / cam `--c-orange` / xanh lá `--c-success` / tím `--c-violet`) + icon trắng 24. Phải: nhãn `small` `--c-text-2`, số `kpi` `--c-text`. Dưới: dòng chú thích `caption` + icon nhỏ (vd. "65% lower growth").

**c) `dark` (Fiori — "Inbox Total")** — nền `--c-dark`, nhãn trắng 85%, **số `--c-on-dark-accent`** 32/600. Dùng ≤ 1 thẻ/hàng, cho chỉ số cảnh báo (Vi phạm).

**d) `text` (Fiori — "Received Messages")** — nền trắng; **tiêu đề màu** (xanh lá/đỏ/…) `h3`, số lớn cùng tông 36/600.

Hành vi chung: số dùng `CountUp` 600 ms; khi giá trị đổi → thẻ "nảy" `scale(1.03)` 200 ms; thẻ bấm được (lọc bảng theo trạng thái) có `cursor:pointer` + viền `--ring` khi đang chọn.

### 5.5 Hero card (Star Admin — thẻ thời tiết)
Nền `--g-sky`, bo `--r-md`, cao 220. Trang trí: **2–3 đám mây và dãy núi mờ vẽ bằng SVG inline** (không ảnh ngoài), opacity .6, không animation (hoặc trôi 60 s nếu không reduced-motion). Trái trên: thứ + ngày (`caption`), số lớn `display` 300 (vd. **"3 buổi"**), mô tả `body`. Đáy: dải 7 ngày/6 mốc nhỏ (icon + nhãn) cách đều.
Dùng ở: Dashboard ("Hôm nay": buổi điểm danh/bài thi sắp diễn ra), bảng đồng hồ + tình trạng phòng thi.

### 5.6 Nhãn trạng thái (Status pill) & Badge
Pill cao 24, padding 0 10, `--r-pill`, 12 px/600; nền **soft** của màu, chữ **màu đậm (-600)**, chấm tròn 6 px đầu nhãn. Màu theo §8.
- Trạng thái "đang chạy" (OPEN, RUNNING, IN_PROGRESS): chấm **pulse** (opacity .4↔1, 1.6 s).
- **Badge số** (chuông, vi phạm): tròn 16–20, nền `--c-danger`, chữ trắng 11/600; vi phạm `n/N` đổi màu xanh → vàng (còn 1) → đỏ (đạt N).
- **Tag outline** (cờ phụ `DEVICE_DUP`, "Ngoài danh sách"): viền 1px, nền trắng, chữ cùng màu viền.
- **Online dot**: 8 px, xanh `--c-success` = online, xám `--c-text-3` = offline, có viền trắng 2 px khi đè lên avatar.

### 5.7 Bảng (`DataTable`)
- Bọc trong Card (không viền riêng). **Header**: nền `--c-surface-2`, chữ `small`/600 `--c-text-2` (không HOA), cao 44, sticky. **Hàng**: cao 52 (compact 40), viền dưới 1px `--c-divider`, **không** kẻ cột dọc, **không** zebra.
- Hover hàng: nền `--c-primary-soft`. Hàng đang chọn: nền `--c-primary-soft` + vạch trái 3 px `--c-primary`.
- Ô "người": avatar 36 + tên `body`/500 + dòng phụ `caption` (MSSV/lớp). Ô số: căn phải, `tabular-nums`; **tăng/giảm** kèm mũi tên ▲ `--c-success` / ▼ `--c-danger` (như danh sách Top authors).
- Cột hành động cuối: nhóm Icon-only (Sửa · Xoá), **chỉ hiện khi hover** trên desktop, luôn hiện trên màn cảm ứng.
- Thanh công cụ trên bảng: ô tìm kiếm pill + bộ lọc (select) + (phải) nút xuất/nút thêm. Phân trang dưới phải: ô tròn 32, trang hiện tại nền `--c-primary` chữ trắng; kèm "Hiển thị 20/trang".
- **Hàng live mới**: trượt xuống 8 px + nền `--c-primary-soft` mờ dần 1 s (khớp `docs/06 §5`).
- **Tô hàng theo nghiệp vụ** (class `row--*`, nền soft + vạch trái 3 px cùng màu):
  `row--pending` vàng (ô trạng thái để trống, viền đứt) · `row--out-of-range` cam · `row--violation` đỏ (nháy 1.5 s) · `row--warn` vàng · `row--banned` đỏ · `row--hold` cam.
- > 200 dòng → `el-table-v2`/virtual scroll, tắt animation từng dòng.
- Màn hẹp: cuộn ngang trong khung, cố định cột đầu.

### 5.8 Tab
- **Gạch chân** (Fiori *Last / Current*, tab dưới PageHeader): chữ 14/500 `--c-text-2`; active `--c-primary` + gạch 2 px; gạch **trượt** (transform) 200 ms.
- **Pill** (Fiori *Tab 1 / Tab 2*): cao 28, `--r-pill`; active nền `--c-violet` chữ trắng; còn lại nền `--c-surface-2`. Dùng trong card để đổi chế độ xem.
- **Tab topbar**: xem §4.1.

### 5.9 Dialog / Drawer / Xác nhận
- Dialog bo `--r-lg`, `--sh-dialog`, lớp phủ `rgba(20,30,60,.45)`; vào: `scale(.96)→1` + fade 200 ms. Rộng: nhỏ 420 · vừa 560 · lớn 760; mobile = full-width, bo góc trên.
- Header 18/600 + nút đóng `×`; body padding 20; **footer** căn phải: Huỷ (ghost) + Xác nhận (primary/danger).
- **`ConfirmDialog`** 3 biến thể (khớp `AGENT_PROMPT` §3.10–11):
  - `default` — icon `?` tròn 48 nền `--c-info-soft`.
  - `danger` — icon `!` tròn 48 nền `--c-danger-soft`; nút xác nhận **Danger**; dùng cho xoá, ép nộp, chốt, mở lại, hiện đáp án.
  - `audit` — như `danger` **+ ô "Lý do" bắt buộc** (≥ 5 ký tự) → dùng khi sửa điểm, sửa sau chốt, mở khoá, ngoại lệ cấm thi (có ghi `audit_log`).
- Drawer phải 420 px cho form phụ/timeline SV; đóng bằng `Esc`/nhấn lớp phủ (trừ khi có dữ liệu chưa lưu).

### 5.10 Thông báo
- **Toast** (`ElMessage`/`ElNotification`): góc phải trên, rộng 360, nền trắng, `--sh-pop`, **vạch trái 4 px** theo loại + icon; tự đóng 3 s (lỗi 5 s, có nút đóng). Cuộn thấp hơn topbar.
- **Alert/Banner** nội tuyến: nền soft + vạch trái 4 px + icon; vd. banner vàng "**Còn n ô chưa quyết định**" ở REVIEW (kèm nút *Đến ô đầu tiên*).
- **Modal cảnh báo vi phạm (SV)**: toàn màn, nền `rgba(204,55,97,.92)`, icon `!` trắng 72, chữ "**Cảnh báo n/N**" `display` 56, mô tả 16, nút trắng "Tôi đã hiểu" cao 52. **Không** đóng bằng lớp phủ; chỉ đóng bằng nút.

### 5.11 Thanh tiến độ có số (`ProgressMetric` — Fiori)
Hàng: **% lớn** `h1` 22/600 (màu = màu thanh) + nhãn `small` `--c-text-2` căn phải; dưới là thanh cao **4 px**, track `--c-divider`, fill màu (`--c-danger` · `--c-success` · `--c-indigo` · `--c-warning`), bo pill; fill chạy 400 ms. Lưới 2 × 2 hoặc 4 cột.
Dùng: tiến độ làm bài từng SV (thanh 6 px + chữ nhỏ), % có mặt, % đã chấm.

### 5.12 Avatar & danh sách người
Avatar tròn 36 (44 ở sidebar, 28 trong hàng dày). SV không có ảnh → **chữ cái đầu** trên nền pastel cố định theo hash MSSV (6 tông soft của token). Nhóm avatar chồng nhau −8 px, viền trắng 2.
Mục danh sách: avatar · (tên 14/500 + vai trò/lớp 12 `--c-text-3`) · giá trị phải 14/600 + mũi tên/chấm trạng thái (▼ đỏ, ▲ xanh, ● vàng — đúng ảnh Fiori).

### 5.13 Dropdown, Menu, Tooltip, Breadcrumb
- Dropdown/Popover: nền trắng, viền `--c-divider`, `--sh-pop`, bo `--r-md`, padding 4; mục cao 36, hover `--c-primary-soft`; mục nguy hiểm chữ `--c-danger`.
- Tooltip: nền `--c-dark`, chữ trắng 12, bo `--r-sm`, trễ 300 ms; chỉ bổ sung (không là thông tin duy nhất).
- Breadcrumb (topbar): 13 px trắng 80%, mục cuối trắng đậm; ngăn cách `/`.

### 5.14 Biểu đồ (ECharts — theme `qrTheme`)
Đăng ký 1 theme dùng chung (`styles/echarts-theme.ts`):
- `color`: `[--chart-1 … --chart-6]`. Nền trong suốt. Font `--font-body` 12 px `--c-text-2`.
- **Cột 2 lớp** (Sessions/Views): lớp đậm `--chart-bar-dark` chồng lớp nhạt `--chart-bar-light`, `barWidth` ~12, bo đỉnh 2 px.
- **Vùng** (Total Leads): đường 2 px `--c-warning`, `smooth`, vùng tô gradient `rgba(245,184,46,.35)→0`; chỉ hiện chấm khi hover.
- Lưới ngang đứt `--chart-grid`, **không** trục dọc/đường trục; tooltip nền trắng `--sh-pop` bo 8.
- Chú giải trên cùng, ô vuông 10 px. Khung biểu đồ cao 220–280, luôn có tiêu đề + đơn vị. Animation mặc định 600 ms; tắt khi reduced-motion.
- Gợi ý biểu đồ: *Tỷ lệ có mặt theo buổi* (vùng) · *Phân bố điểm* (cột 2 lớp) · *Chuyên cần theo lớp học phần* (`ProgressMetric`) · *Vi phạm theo loại* (cột ngang).

### 5.15 `QrCard`
Nền trắng, bo `--r-xl`, viền `--c-border`, `--sh-card`, padding 20. QR mặc định 240 (chế độ chiếu §4.4), nền trắng thuần để dễ quét. Dưới QR: **mã 6 số** `font-mono` 28/600 `letter-spacing:.3em` + chú thích "Chưa dùng nhập" `caption`; hàng nút: *Sao chép liên kết* (Outline) · *Chiếu toàn màn* (Gradient). Trạng thái buổi hiển thị bằng pill ở góc trên phải; khi không còn OPEN, phủ lớp mờ + chữ "Đã đóng".

### 5.16 `ExamTimerRing` (đồng hồ thi, SV)
Vòng SVG 64 px (mobile) / 88 px (desktop), nét 6, track `--c-divider`; nét tiến độ `--c-primary`, **đổi `--c-danger` khi còn < 5 phút** và pulse nhẹ; giữa là `mm:ss` `tabular-nums` 16/600. Cố định ở thanh trên của `ExamTake`. Đổi màu bằng transition `stroke` 300 ms.

### 5.17 Trạng thái rỗng · tải · lỗi (bắt buộc ở mọi view)
- **Loading**: skeleton khớp hình dạng nội dung (thẻ KPI, hàng bảng), shimmer `linear-gradient(90deg,#F0F2F7,#F8F9FC,#F0F2F7)` quét 1.2 s; không dùng spinner toàn trang trừ lần tải đầu của route.
- **Empty**: SVG minh hoạ nhẹ (mây/núi như hero) 120 px + tiêu đề `h3` + gợi ý `small` + nút CTA phù hợp ("Chưa có buổi điểm danh — Tạo buổi đầu tiên").
- **Error**: icon `!` đỏ + thông điệp thân thiện + nút **Thử lại**; lỗi mạng ghi rõ "Mất kết nối", tự thử lại nền (backoff) khi có realtime.

---

## 6. Ánh xạ sang Element Plus (ghi đè bằng biến CSS)

Tạo `styles/element-overrides.scss` (nhập **sau** `element-plus/dist/index.css`). **Không** sửa file trong `node_modules`.

```scss
:root {
  --el-color-primary: var(--c-primary);
  --el-color-primary-light-3: #7CB8EE; --el-color-primary-light-5: #A2CCF3;
  --el-color-primary-light-7: #C7E0F8; --el-color-primary-light-8: #DAEBFB;
  --el-color-primary-light-9: #ECF4FD; --el-color-primary-dark-2: #367AB9;

  --el-color-success: var(--c-success);  --el-color-success-light-9: var(--c-success-soft);
  --el-color-warning: var(--c-warning);  --el-color-warning-light-9: var(--c-warning-soft);
  --el-color-danger:  var(--c-danger);   --el-color-danger-light-9:  var(--c-danger-soft);
  --el-color-info:    var(--c-info);     --el-color-info-light-9:    var(--c-info-soft);

  --el-bg-color: var(--c-surface);       --el-bg-color-page: var(--c-bg);
  --el-text-color-primary: var(--c-text);   --el-text-color-regular: var(--c-text);
  --el-text-color-secondary: var(--c-text-2); --el-text-color-placeholder: var(--c-text-3);
  --el-border-color: var(--c-border-strong);  --el-border-color-light: var(--c-border);
  --el-border-color-lighter: var(--c-divider); --el-fill-color-light: var(--c-surface-2);

  --el-font-family: var(--font-body);  --el-font-size-base: 14px;
  --el-border-radius-base: var(--r-sm); --el-border-radius-small: var(--r-xs);
  --el-border-radius-round: var(--r-pill);
  --el-component-size: 40px; --el-component-size-small: 32px; --el-component-size-large: 48px;
  --el-box-shadow: var(--sh-pop); --el-box-shadow-light: var(--sh-card);
  --el-box-shadow-dark: var(--sh-dialog);
  --el-table-header-bg-color: var(--c-surface-2);
  --el-table-row-hover-bg-color: var(--c-primary-soft);
  --el-mask-color: rgba(20, 30, 60, .45);
}
.el-button { font-weight: 500; transition: all var(--dur-fast) var(--ease); }
.el-button--success { --el-button-bg-color: var(--c-success); }        /* = nút CTA */
.el-card, .el-dialog { border-radius: var(--r-md); }
.el-dialog { border-radius: var(--r-lg); box-shadow: var(--sh-dialog); }
.el-table th.el-table__cell { font-weight: 600; font-size: 13px; color: var(--c-text-2); }
.el-input__wrapper:focus-within, .el-select__wrapper.is-focused { box-shadow: 0 0 0 1px var(--c-primary) inset, var(--ring); }
```

- Mapping nhanh: **CTA** = `el-button type="success"` · **Primary** = `type="primary"` · **Danger** = `type="danger"` · **Outline** = `plain` · **Ghost** = `text` · **Pill** = `round`.
- Icon: chỉ dùng `@element-plus/icons-vue` (đã đi kèm), nét 1.5–2, **cấm emoji làm icon** trong UI.
- Component tự viết (§5) đặt ở `frontend/src/components/ui/` và xuất khẩu qua `index.ts`.

---

## 7. Áp dụng cho từng màn hình

| Màn (route) | Layout | Cấu trúc & thành phần |
|---|---|---|
| `/login` | Trang riêng | Nền `--g-hero` toàn màn; thẻ đăng nhập trắng giữa trang (rộng 400, bo `--r-lg`, `--sh-dialog`); logo + "QR Attend & Exam"; 2 input cao 48; nút Primary full-width; khoá tạm: banner cam "Thử lại sau **mm:ss**" (đếm ngược `tabular-nums`) |
| `/change-password` | Trang riêng như login | Thẻ có 3 ô + thanh độ mạnh mật khẩu (`ProgressMetric` 4 px), không có menu |
| `/admin/users` | AdminLayout | PageHeader + CTA *Tạo tài khoản*; `DataTable`; cột *Trạng thái* = pill (Hoạt động xanh · Khoá tạm cam "đến hh:mm (cấp n)" · Bị khoá đỏ); nút Khoá/Mở khoá có `ConfirmDialog` |
| `/` Dashboard | TeacherLayout | Hàng 1: 4 `StatCard icon`. Hàng 2: Hero "Hôm nay" (⅓) + Card *Tỷ lệ có mặt* biểu đồ vùng (⅔). Hàng 3: Card *Phân bố điểm* (cột 2 lớp) + Card *Cảnh báo chuyên cần* (danh sách avatar vàng/đỏ) + 4 `ProgressMetric`. Hàng cuối: 3 `StatCard text`/1 `dark` |
| `/catalog/*` | TeacherLayout | PageHeader + CTA *Thêm…*; Card chứa thanh công cụ + `DataTable`; thêm/sửa trong Dialog vừa; import Excel = Dialog lớn có vùng thả file (viền đứt `--c-primary`, bo `--r-md`) và bảng lỗi từng dòng |
| `/attendance` | TeacherLayout | Danh sách buổi: bảng + pill trạng thái (DRAFT/OPEN/REVIEW/FINALIZED), lọc theo lớp học phần |
| `/attendance/:id` **OPEN** | TeacherLayout | Trên: dải `StatCard gradient` (Có mặt · Muộn · Ngoài phạm vi · Chờ xác nhận · Chưa quét). Dưới 2 cột: Trái `QrCard` (⅓); phải Card *Danh sách live* (bảng, dòng mới trượt, `row--out-of-range`, `row--pending`). PageHeader: nút *Chiếu*, *Hoàn thành* (Primary) |
| `/attendance/:id` **REVIEW** | TeacherLayout | Banner vàng "Còn n ô chưa quyết định"; bảng CRUD inline (select trạng thái dạng pill-select, ghi chú, thêm/xoá); nút *Chốt* (CTA) **disabled** tới khi n = 0 kèm tooltip lý do; `ConfirmDialog danger` ghi "Chốt sẽ cộng buổi này vào điểm danh toàn phần" |
| `/attendance/:id` **FINALIZED** | TeacherLayout | Như REVIEW nhưng chỉ đọc (viền khoá 🔒 icon), nút *Mở lại* → `ConfirmDialog audit`; nút xuất 3 định dạng (Outline + dropdown) |
| Tổng hợp lớp học phần | TeacherLayout | Ma trận SV × buổi trong Card cuộn ngang; ô là pill nhỏ (✓ · M · P · V); cột *Điểm chuyên cần* + *Trạng thái* (**xanh/vàng/đỏ**, đỏ = pill "Cấm thi"); `row--warn`/`row--banned` |
| `/attendance/:id/present` | Toàn màn | Xem §4.4 |
| `/exams`, `/exams/:id/edit` | TeacherLayout | Danh sách đề: bảng + pill trạng thái bài thi (`DRAFT`, `PUBLISHED`, `RUNNING`, `ENDED`, `FINALIZED` / `Đã hoàn thành`). Soạn đề: luôn hiển thị trực tiếp đáp án đúng cho giảng viên (`forceIncludeAnswers=true`), không che `••••` và không có bộ đếm 15 s; có nút *Xem trước kiểu SV* (ẩn đáp án để chiếu lớp); kiểm tra lưu đề tuần tự từ câu 1 → N (câu tự luận không bắt buộc đáp án) |
| `/exams/:id/room` **Lobby** | TeacherLayout | `QrCard` (1 URL HTTPS sạch duy nhất) + danh sách SV vào live; SV `HOLD` = `row--hold` cam + nút *Cho phép vào* / *Cho phép tất cả (`HOLD`)* · *Từ chối* · *Reset lượt*; CTA *Bắt đầu* |
| `/exams/:id/room` **Giám sát** | TeacherLayout | Hàng thẻ KPI: Tổng thí sinh · Đang làm bài · Có vi phạm · Đã nộp bài · Chờ duyệt (`HOLD`). Khung chính khoá bố cục 2 cột ổn định (`grid-template-columns: minmax(0, 1fr) 340px`, chỉ xếp dọc khi `≤ 640px`): trái bảng attempts, phải cột *Nhật ký vi phạm & Hoạt động* `sticky` rộng cố định `340px` (không bị trôi khi zoom trình duyệt). Click SV → Drawer timeline |
| `/exams/:id/grading` | TeacherLayout | Header có nút *Quay lại danh sách* + *Phòng giám sát*. Trái: danh sách SV + lọc Chờ chấm/Đã chấm + điều hướng `← SV trước / SV kế tiếp →`; phải: từng câu là Card (hỗ trợ mốc điểm nhanh `0%..100%` cho tự luận); **dưới cùng danh sách câu hỏi**: thẻ tổng kết điểm (`.attempt-summary-card`) to rõ không tràn viền + *Sửa điểm tổng* (`audit`) + *Chốt điểm* (tự kết thúc bài `RUNNING` nếu hết SV đang thi) |
| `/history` | TeacherLayout | Cây Khoa → Lớp → Môn → Bài thi (panel trái, mục chọn có vạch `--c-primary`) + bảng kết quả bên phải |
| `/a/:qrToken` (SV) | PublicLayout | Xem §4.3. Thành công: vòng tròn xanh 72 + dấu tick vẽ nét 400 ms + giờ. **Ngoài phạm vi**: nền `--c-orange-soft`, icon cam, "Bạn cách lớp xxx m, bị ghi vắng" + nút *Thử lại*. **Thiếu GPS**: nền vàng soft "Đang chờ giảng viên xác nhận" + hướng dẫn bật vị trí chính xác cao |
| `/e/:joinToken` Join/Lobby | PublicLayout | Form → "Đang chờ giảng viên bắt đầu" (vòng pulse xanh). `HOLD`: màn cam "Chưa xác minh vị trí" + *Thử lại* |
| `ExamTake` | PublicLayout (không header) | Thanh trên dính: `ExamTimerRing` + "Câu 3/20"; dải điều hướng câu (ô tròn 36: đã làm = xanh, chưa = viền xám, hiện tại = viền `--c-primary` 2 px); thẻ câu hỏi; đáp án là **thẻ lựa chọn** cao ≥ 52 (chọn = viền `--c-primary` + nền soft + tick); đáy: *Trước* · *Sau* · *Nộp* (Primary, mở `ConfirmDialog`) |
| `ExamDone` | PublicLayout | MCQ: điểm `display` (CountUp) trong vòng gradient; ESSAY: icon tick + "Đã nộp bài — điểm sẽ được thông báo sau"; mã tra cứu dạng `font-mono` có nút sao chép |
| `/result` | PublicLayout | Form MSSV + mã tra cứu → thẻ kết quả |

---

## 8. Trạng thái nghiệp vụ → màu (bảng duy nhất, không tự chọn khác)

**Điểm danh (bản ghi)**
| Giá trị | Nhãn | Pill |
|---|---|---|
| `PRESENT` | Có mặt | success |
| `LATE` | Đi muộn | warning |
| `EXCUSED` | Vắng có phép | info |
| `UNEXCUSED` | Vắng không phép | danger |
| `PENDING` | *(ô trống)* | ô **trống nền vàng soft, viền đứt `--c-warning`**; cả hàng `row--pending` |
| cờ `OUT_OF_RANGE` | Ngoài phạm vi (xxx m) | tag + `row--out-of-range` (cam) |
| cờ `DEVICE_DUP` | Trùng thiết bị | tag outline violet |
| ngoài roster | Ngoài danh sách | tag outline xám |

**Vòng đời**
| Đối tượng | Giá trị → màu |
|---|---|
| Buổi điểm danh | `DRAFT` xám · `OPEN` xanh lá + pulse · `REVIEW` xanh dương (info) · `FINALIZED` tím (`--c-violet` soft) |
| Bài thi | `DRAFT` xám · `PUBLISHED` info · `RUNNING` xanh lá + pulse · `ENDED` xám đậm (`--c-dark` soft) · `GRADING` vàng · `FINALIZED` tím |
| Lượt thi | `JOINED` info · `HOLD` cam · `IN_PROGRESS` xanh lá · `SUBMITTED` xanh ngọc (`--c-teal` soft) · `DENIED` đỏ outline |
| Chấm | `Chưa chấm` vàng · `Đã chấm` xanh lá · `FINAL` tím |
| Tài khoản | Hoạt động xanh lá · Khoá tạm cam · Bị khoá đỏ |

**Chuyên cần theo môn (`02 §1`)**: `GREEN` xanh lá · `YELLOW` vàng (nền hàng `--c-warning-soft`) · `RED` đỏ + pill **"Cấm thi"** (nền hàng `--c-danger-soft`). Màu luôn đi kèm **chữ/biểu tượng** (không chỉ dựa vào màu).

**Vi phạm**: `INFO` xám xanh (`--c-text-3`) · `WARN` vàng · `CRITICAL` đỏ; đếm tính vi phạm `n/N` xem §5.6.

---

## 9. Animation (bổ sung cho `docs/06 §7`)

- Chỉ animate `transform` + `opacity` (và `stroke-dashoffset`/`background-position` cho tick/shimmer); 150–300 ms, easing `var(--ease)`. **Cấm** animate `width/height/top/left/box-shadow lớn`.
- Chuyển trang: fade + trượt 8 px (`mode="out-in"`). Dialog: scale .96→1 + fade 200 ms. Dropdown: fade + trượt 4 px.
- Thẻ: hover nâng 2 px (200 ms). Nút: §5.1. Số: `CountUp` 600 ms. Thanh tiến độ: 400 ms.
- Danh sách live: `TransitionGroup` (vào: trượt xuống + highlight; ra: fade; di chuyển: FLIP). **Không** animate từng dòng khi cập nhật > 50 dòng một lúc.
- Vi phạm: dòng nháy đỏ 1.5 s; badge pulse; thẻ giám sát rung ±2 px / 300 ms.
- Skeleton shimmer 1.2 s lặp. Trạng thái "đang chạy" pulse 1.6 s.
- `@media (prefers-reduced-motion: reduce)`: tắt toàn bộ ở trên, chỉ giữ đổi màu tức thì. Trang SV dùng bộ rút gọn (fade + tick), không hiệu ứng nền.

---

## 10. Responsive

| Điểm gãy | Hành vi |
|---|---|
| ≥ 1280 | Layout đầy đủ, sidebar 240, lưới KPI 4–5 cột |
| 1024–1279 | Sidebar thu gọn 72 (chỉ icon, tooltip), KPI 3 cột |
| 768–1023 | Sidebar thành drawer; KPI 2 cột; 2 cột nội dung xếp dọc |
| < 768 | Trang giáo viên vẫn dùng được (bảng cuộn ngang, dialog full-width); **Trang SV** theo §4.3 |
| < 400 | Giảm padding card còn 16, cỡ số KPI 24 |

- Khoảng an toàn tai thỏ/thanh Home: `padding-bottom: env(safe-area-inset-bottom)` cho thanh dính đáy; `viewport-fit=cover`.
- Chế độ chiếu tối ưu 16:9 từ 1280 × 720; vẫn đọc được ở 1024 × 768.
- Nội dung nhập của SV hiển thị bằng `{{ }}` (escape), **cấm `v-html`**.

---

## 11. Khả năng truy cập & dễ đọc

- Chữ thường ≥ 4.5:1 trên nền thẻ; chữ lớn (≥ 24 px hoặc ≥ 19 px đậm) ≥ 3:1. Chữ nhỏ **không** đặt trên gradient sáng; số lớn trên gradient phải ≥ 24 px/600.
- Focus nhìn thấy rõ (`--ring`) trên mọi phần tử tương tác; thứ tự Tab hợp lý; dialog giữ focus bên trong và trả focus khi đóng.
- Không truyền thông tin chỉ bằng màu: trạng thái luôn kèm nhãn chữ/icon (đặc biệt vàng/đỏ cấm thi, cam ngoài phạm vi).
- Mục tiêu chạm ≥ 44 px (SV); nút icon-only có `aria-label` tiếng Việt; biểu đồ có bảng số liệu thay thế/`aria-label` mô tả.
- Âm báo vi phạm (tuỳ chọn) có công tắc tắt/bật, mặc định tắt.

---

## 12. Những điều CẤM / tránh

1. Hard-code màu/bóng/bo góc trong `.vue`; tạo biến thể nút/thẻ "chế" ngoài §5.
2. Dùng Poppins; link Google Fonts, CDN, ảnh/biểu tượng ngoài (LAN có thể offline). Mọi ảnh/icon/font phải đóng gói cục bộ.
3. Gradient trên bảng, form, dialog, nền trang; > 1 nút CTA xanh lá trong vùng nội dung của 1 màn; thẻ KPI gradient nhiều hơn 5 màu cùng lúc.
4. Chữ HOA toàn bộ, chữ < 12 px, chữ trắng nhỏ trên gradient sáng.
5. Emoji thay icon; animation nặng, vòng lặp vô hạn ngoài pulse trạng thái; hiệu ứng trên trang SV ngoài bộ rút gọn.
6. Thêm thư viện UI/icon/animation mới (nếu bắt buộc phải thêm → ghi `ARCHITECTURE.md` mục *Quyết định*).
7. Dùng `v-html` cho dữ liệu người dùng; hiển thị đáp án đúng ở màn SV (xem `AGENT_PROMPT` §3.3).
8. Màn thiếu loading/empty/error; thao tác phá huỷ không có `ConfirmDialog`.

---

## 13. Checklist nghiệm thu UI (agent tự chạy sau mỗi màn)

- [ ] Chỉ dùng token `var(--…)`; không còn mã hex/px bo góc trong component (`grep -E "#[0-9A-Fa-f]{3,6}" src/views src/components` chỉ ra kết quả ở `tokens.scss`/biểu đồ).
- [ ] Khung đúng §4 (sidebar + topbar gradient + PageHeader vạch trái); tối đa 1 CTA xanh lá trong vùng nội dung.
- [ ] Thẻ KPI dùng đúng biến thể §5.4, số `CountUp`, chữ đủ tương phản.
- [ ] Bảng theo §5.7: header không HOA, hàng 52, hover soft, hàng live trượt + highlight, tô hàng nghiệp vụ.
- [ ] Trạng thái dùng bảng §8; màu luôn kèm chữ.
- [ ] Form: nhãn trên, lỗi tiếng Việt, focus ring, cao 40/48.
- [ ] Phá huỷ/ghi audit dùng `ConfirmDialog` đúng biến thể (`danger`/`audit` có ô lý do).
- [ ] Có skeleton · empty · error + nút *Thử lại*.
- [ ] Animation §9; bật `prefers-reduced-motion` → không còn chuyển động.
- [ ] Trang SV: kiểm tra trên màn 360 × 640: nút ≥ 44, font ≥ 16 trong ô nhập, thanh dính đáy không che nội dung, không cuộn ngang.
- [ ] Chạy thử không lỗi console; font hiển thị đủ dấu tiếng Việt khi **ngắt internet**.
- [ ] Màn chiếu đọc được từ xa (QR quét được ở khoảng cách lớp học, mã 6 số rõ).

---

## 14. Gắn vào dự án `qr-attend-exam`

1. Chép file này → `docs/10-ui-style-guide.md`; chép thư mục `reference/` → `docs/assets/ui-reference/` (sửa đường dẫn ảnh ở §1 cho khớp).
2. `README.md`: thêm dòng vào cây thư mục: `│  ├─ 10-ui-style-guide.md    # phong cách giao diện (Fiori × Star Admin): token, component, màn hình`.
3. `AGENT_PROMPT.md` §3 thêm **quy tắc 14**: *"Mọi giao diện tuân theo `docs/10-ui-style-guide.md`: chỉ dùng token `var(--…)`, component §5, bảng màu trạng thái §8; không hard-code màu, không thêm thư viện UI. Làm xong mỗi màn chạy checklist §13."* Thêm `docs/10` vào danh sách tài liệu bắt buộc đọc ở §7 (Bắt đầu) và vào *Prompt khởi động* (§0): "…và `docs/10-ui-style-guide.md` khi làm phần giao diện".
4. `docs/06-frontend-design.md` §1: thêm câu *"Diện mạo & component UI: xem `docs/10`; animation: §7 file này là chuẩn."*
5. `docs/08-development-plan.md` thêm task (không đổi mã task cũ):
   - **P0.6** Cài font cục bộ (Be Vietnam Pro, Roboto — subset vietnamese), tạo `styles/tokens.scss`, `element-overrides.scss`, `echarts-theme.ts`; dựng `TeacherLayout`/`AdminLayout`/`PublicLayout` rỗng + `PageHeader`; bộ component nền `components/ui/` (`StatCard`, `StatusPill`, `ProgressMetric`, `ConfirmDialog`, `EmptyState`, `SkeletonCard`, `QrCard`). *Làm trước P1.4.*
   - **P9.1** (mở rộng) rà soát toàn bộ view theo checklist §13, chụp ảnh màn hình đối chiếu với `reference/`.
6. Các component UI trong file này **không** cần mã `NEW-xxx` (là hiện thực hoá giao diện). Chỉ chức năng mới ngoài yêu cầu mới ghi `NEW-xxx` theo `AGENT_PROMPT` §4.3.

---

## 15. Mẫu prompt giao việc từng màn (dán nguyên văn, đổi tên màn)

**Dashboard**
```
Dựng màn "/" (Dashboard) theo docs/10 §7: TeacherLayout. Hàng 1: 4 StatCard biến thể icon (Buổi điểm danh,
Tỷ lệ có mặt, Bài thi đang mở, SV cảnh báo chuyên cần). Hàng 2: Hero card "Hôm nay" (⅓) + Card biểu đồ vùng
tỷ lệ có mặt theo buổi (⅔, theme qrTheme). Hàng 3: cột 2 lớp phân bố điểm + danh sách avatar SV vàng/đỏ + 4 ProgressMetric.
Có skeleton/empty/error. Dữ liệu qua store, không reload. Xong chạy checklist §13.
```
**Phòng điểm danh OPEN**
```
Dựng /attendance/:id ở trạng thái OPEN theo docs/10 §7 và docs/06 §5: dải StatCard gradient (Có mặt xanh, Muộn cam,
Ngoài phạm vi đỏ, Chờ xác nhận tím, Chưa quét cyan) dùng CountUp; trái QrCard + mã 6 số; phải DataTable live
(dòng mới trượt + highlight 1 s, row--out-of-range cam, row--pending vàng ô trống). Nút "Chiếu" mở /present theo §4.4.
```
**Giám sát thi**
```
Dựng /exams/:id/room (giám sát) theo docs/10 §7: StatCard gradient Đã vào/Đang làm/Đã nộp + StatCard dark cho Vi phạm;
bảng attempts (chấm online, progress 6px, badge vi phạm n/N, hành động Cảnh báo/Ép nộp bằng ConfirmDialog danger);
feed sự kiện bên phải với chấm màu theo severity; click SV mở Drawer timeline; dòng vi phạm nháy đỏ 1.5s.
```
**Trang sinh viên điểm danh (mobile)**
```
Dựng /a/:qrToken theo docs/10 §4.3 và §7: PublicLayout mobile-first (header --g-hero 56px, card thông tin buổi,
input MSSV/Họ tên cao 48 font 16, nút "Điểm danh" 52px dính đáy). Làm đủ 4 màn kết quả: thành công (tick xanh),
ngoài phạm vi (cam + Thử lại), thiếu GPS (vàng + hướng dẫn), lỗi mạng. Kiểm thử ở 360×640, không cuộn ngang.
```

---

## Phụ lục — Điều cần quan sát trong 2 ảnh tham khảo

**Ảnh 1 (`fiori-gradient-dashboard.png`)**: header tím–xanh gradient; page header có **vạch tím dọc bên trái** + tab ngang + nút ★ tối + nút xanh lá; 3 thẻ KPI gradient (hồng–tím, xanh lơ, xanh lá) nhãn trái / số phải; 2 card lớn có icon nhỏ ở tiêu đề, tab *Last/Current* gạch chân và pill *Tab 1/Tab 2* tím; biểu đồ vùng vàng; cột 2 lớp xanh đậm/nhạt; danh sách avatar + giá trị + mũi tên ▲▼; 4 thanh tiến độ có % lớn; thẻ chữ màu (xanh/đỏ) và thẻ tối số vàng.

**Ảnh 2 (`star-admin-dashboard.png`)**: sidebar trắng với hồ sơ + chấm online + nút **xanh lá "New Project"**; menu icon + chữ mảnh; topbar gradient xanh ngọc → xanh dương có tab và chuông huy hiệu đỏ; 4 thẻ KPI trắng icon vuông màu (đỏ/cam/xanh lá/tím) + số lớn + chú thích nhỏ; hero card nền trời xanh với mây/núi, số lớn mảnh; card "Performance History" số lớn mảnh (+45.2%, −35.3%) + thanh tiến độ xanh mảnh.

> Cần chỉnh sắc độ? Chỉ sửa **`tokens.scss`** (§2) — toàn bộ giao diện đổi theo, không cần đụng component.
