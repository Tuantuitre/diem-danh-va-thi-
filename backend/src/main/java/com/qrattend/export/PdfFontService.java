package com.qrattend.export;

import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.pdf.BaseFont;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.awt.*;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

@Slf4j
@Service
public class PdfFontService {

    private BaseFont baseFont;

    public PdfFontService() {
        initBaseFont();
    }

    private void initBaseFont() {
        try {
            // 1. Try classpath resource fonts/arial.ttf
            ClassPathResource res = new ClassPathResource("fonts/arial.ttf");
            if (res.exists()) {
                try (InputStream is = res.getInputStream()) {
                    byte[] bytes = is.readAllBytes();
                    baseFont = BaseFont.createFont("arial.ttf", BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, bytes, null);
                    log.info("Loaded embedded Arial font for OpenPDF");
                    return;
                }
            }

            // 2. Try Windows Fonts directory
            Path winFont = Path.of("C:", "Windows", "Fonts", "arial.ttf");
            if (Files.exists(winFont)) {
                baseFont = BaseFont.createFont(winFont.toString(), BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
                log.info("Loaded system Arial font from {}", winFont);
                return;
            }

            // Fallback
            baseFont = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
        } catch (Exception e) {
            log.warn("Could not load Arial font for PDF, falling back to HELVETICA: {}", e.getMessage());
            try {
                baseFont = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
            } catch (Exception ignored) {
            }
        }
    }

    public Font getRegular(float size) {
        return new Font(baseFont, size, Font.NORMAL, Color.BLACK);
    }

    public Font getBold(float size) {
        return new Font(baseFont, size, Font.BOLD, Color.BLACK);
    }

    public Font getItalic(float size) {
        return new Font(baseFont, size, Font.ITALIC, Color.BLACK);
    }

    public Font getColor(float size, int style, Color color) {
        return new Font(baseFont, size, style, color);
    }
}
