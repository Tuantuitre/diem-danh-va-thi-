package com.qrattend.export;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.qrattend.attendance.AttendanceRecord;
import com.qrattend.attendance.AttendanceRecordRepository;
import com.qrattend.attendance.AttendanceSession;
import com.qrattend.attendance.AttendanceSessionRepository;
import com.qrattend.catalog.*;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.user.User;
import com.qrattend.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceSessionExportService {

    private final AttendanceSessionRepository attendanceSessionRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final SubjectRepository subjectRepository;
    private final ClassGroupRepository classGroupRepository;
    private final FacultyRepository facultyRepository;
    private final UserRepository userRepository;
    private final PdfFontService pdfFontService;

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    public record ExportResult(byte[] bytes, String fileName, ExportFormat format) {}

    @Transactional(readOnly = true)
    public ExportResult exportSession(Long sessionId, ExportFormat format, Long teacherId) {
        AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh có ID: " + sessionId));

        CourseSection cs = courseSectionRepository.findById(session.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần liên kết"));

        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền xuất dữ liệu buổi điểm danh của giảng viên khác");
        }

        Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
        ClassGroup classGroup = classGroupRepository.findById(cs.getClassId()).orElse(null);
        Faculty faculty = classGroup != null && classGroup.getFacultyId() != null
                ? facultyRepository.findById(classGroup.getFacultyId()).orElse(null)
                : null;
        User teacher = userRepository.findById(cs.getTeacherId()).orElse(null);

        List<AttendanceRecord> records = attendanceRecordRepository.findBySessionIdOrderByStudentCodeAsc(sessionId);

        String subjectName = subject != null ? subject.getName() : "MonHoc";
        String className = classGroup != null ? classGroup.getCode() : "Lop";
        String dateStr = session.getCreatedAt() != null ? session.getCreatedAt().format(DAY_FORMAT) : "20261024";

        String safeSubject = ExportUtil.toSafeFileName(subjectName);
        String safeClass = ExportUtil.toSafeFileName(className);
        String baseName = "DiemDanh_" + safeSubject + "_" + safeClass + "_Buoi" + session.getSessionNo() + "_" + dateStr;
        String fileName = baseName + "." + format.getExtension();

        byte[] fileBytes;
        switch (format) {
            case XLSX -> fileBytes = exportXlsx(session, cs, subject, classGroup, faculty, teacher, records);
            case DOCX -> fileBytes = exportDocx(session, cs, subject, classGroup, faculty, teacher, records);
            case PDF -> fileBytes = exportPdf(session, cs, subject, classGroup, faculty, teacher, records);
            default -> fileBytes = exportXlsx(session, cs, subject, classGroup, faculty, teacher, records);
        }

        return new ExportResult(fileBytes, fileName, format);
    }

    // --- XLSX ---
    private byte[] exportXlsx(
            AttendanceSession session,
            CourseSection cs,
            Subject subject,
            ClassGroup classGroup,
            Faculty faculty,
            User teacher,
            List<AttendanceRecord> records
    ) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {

            org.apache.poi.ss.usermodel.Sheet sheet = workbook.createSheet("DiemDanh_Buoi_" + session.getSessionNo());
            sheet.setDisplayGridlines(true);

            // Title style
            CellStyle titleStyle = workbook.createCellStyle();
            XSSFFont titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 16);
            titleFont.setColor(IndexedColors.DARK_BLUE.getIndex());
            titleStyle.setFont(titleFont);
            titleStyle.setAlignment(HorizontalAlignment.CENTER);

            // Subtitle style
            CellStyle subStyle = workbook.createCellStyle();
            XSSFFont subFont = workbook.createFont();
            subFont.setItalic(true);
            subStyle.setFont(subFont);
            subStyle.setAlignment(HorizontalAlignment.CENTER);

            // Header table style
            CellStyle headerTableStyle = workbook.createCellStyle();
            XSSFFont headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerTableStyle.setFont(headerFont);
            headerTableStyle.setFillForegroundColor(IndexedColors.ROYAL_BLUE.getIndex());
            headerTableStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerTableStyle.setAlignment(HorizontalAlignment.CENTER);
            headerTableStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            headerTableStyle.setBorderBottom(BorderStyle.THIN);
            headerTableStyle.setBorderTop(BorderStyle.THIN);
            headerTableStyle.setBorderLeft(BorderStyle.THIN);
            headerTableStyle.setBorderRight(BorderStyle.THIN);

            // Cell border style
            CellStyle cellStyle = workbook.createCellStyle();
            cellStyle.setBorderBottom(BorderStyle.THIN);
            cellStyle.setBorderTop(BorderStyle.THIN);
            cellStyle.setBorderLeft(BorderStyle.THIN);
            cellStyle.setBorderRight(BorderStyle.THIN);

            // Status colors
            CellStyle presentStyle = workbook.createCellStyle();
            presentStyle.cloneStyleFrom(cellStyle);
            presentStyle.setFillForegroundColor(IndexedColors.LIGHT_GREEN.getIndex());
            presentStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            CellStyle lateStyle = workbook.createCellStyle();
            lateStyle.cloneStyleFrom(cellStyle);
            lateStyle.setFillForegroundColor(IndexedColors.LIGHT_ORANGE.getIndex());
            lateStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            CellStyle excusedStyle = workbook.createCellStyle();
            excusedStyle.cloneStyleFrom(cellStyle);
            excusedStyle.setFillForegroundColor(IndexedColors.LIGHT_TURQUOISE.getIndex());
            excusedStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            CellStyle unexcusedStyle = workbook.createCellStyle();
            unexcusedStyle.cloneStyleFrom(cellStyle);
            unexcusedStyle.setFillForegroundColor(IndexedColors.ROSE.getIndex());
            unexcusedStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // Row 0: Title
            Row r0 = sheet.createRow(0);
            org.apache.poi.ss.usermodel.Cell c0 = r0.createCell(0);
            c0.setCellValue("BẢNG ĐIỂM DANH BUỔI HỌC — BUỔI SỐ " + session.getSessionNo());
            c0.setCellStyle(titleStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 5));

            // Row 1: Status stamp
            Row r1 = sheet.createRow(1);
            org.apache.poi.ss.usermodel.Cell c1 = r1.createCell(0);
            String statusText = "FINALIZED".equals(session.getStatus())
                    ? "BẢN CHÍNH THỨC (ĐÃ CHỐT VÀO ĐIỂM CHUYÊN CẦN)"
                    : "BẢN TẠM TÍNH (ĐANG TRONG GIAI ĐOẠN RÀ SOÁT)";
            c1.setCellValue(statusText);
            c1.setCellStyle(subStyle);
            sheet.addMergedRegion(new CellRangeAddress(1, 1, 0, 5));

            // Metadata rows
            int rowIdx = 3;
            Row rInfo1 = sheet.createRow(rowIdx++);
            rInfo1.createCell(0).setCellValue("Khoa: " + (faculty != null ? faculty.getName() : "—"));
            rInfo1.createCell(3).setCellValue("Môn học: " + (subject != null ? subject.getName() : "—"));

            Row rInfo2 = sheet.createRow(rowIdx++);
            rInfo2.createCell(0).setCellValue("Lớp: " + (classGroup != null ? classGroup.getName() : "—"));
            rInfo2.createCell(3).setCellValue("Học kỳ: " + cs.getTerm());

            Row rInfo3 = sheet.createRow(rowIdx++);
            rInfo3.createCell(0).setCellValue("Giảng viên: " + (teacher != null ? teacher.getFullName() : "—"));
            rInfo3.createCell(3).setCellValue("Thời gian: " + (session.getOpenedAt() != null ? session.getOpenedAt().format(DATE_FORMAT) : "—"));

            rowIdx++; // Blank row

            // Table Header
            Row headerRow = sheet.createRow(rowIdx++);
            String[] headers = {"STT", "MSSV", "Họ và tên", "Trạng thái", "Giờ điểm danh", "Ghi chú"};
            for (int i = 0; i < headers.length; i++) {
                org.apache.poi.ss.usermodel.Cell h = headerRow.createCell(i);
                h.setCellValue(headers[i]);
                h.setCellStyle(headerTableStyle);
            }

            int stt = 1;
            int presentCount = 0;
            int lateCount = 0;
            int excusedCount = 0;
            int unexcusedCount = 0;

            for (AttendanceRecord rec : records) {
                Row row = sheet.createRow(rowIdx++);

                org.apache.poi.ss.usermodel.Cell cStt = row.createCell(0);
                cStt.setCellValue(stt++);
                cStt.setCellStyle(cellStyle);

                org.apache.poi.ss.usermodel.Cell cCode = row.createCell(1);
                cCode.setCellValue(rec.getStudentCode());
                cCode.setCellStyle(cellStyle);

                org.apache.poi.ss.usermodel.Cell cName = row.createCell(2);
                cName.setCellValue(rec.getFullName());
                cName.setCellStyle(cellStyle);

                org.apache.poi.ss.usermodel.Cell cStatus = row.createCell(3);
                String label;
                CellStyle stStyle = cellStyle;
                switch (rec.getStatus()) {
                    case "PRESENT" -> { label = "Có mặt"; stStyle = presentStyle; presentCount++; }
                    case "LATE" -> { label = "Đi trễ"; stStyle = lateStyle; lateCount++; }
                    case "EXCUSED" -> { label = "Có phép"; stStyle = excusedStyle; excusedCount++; }
                    default -> { label = "Vắng KP"; stStyle = unexcusedStyle; unexcusedCount++; }
                }
                cStatus.setCellValue(label);
                cStatus.setCellStyle(stStyle);

                org.apache.poi.ss.usermodel.Cell cTime = row.createCell(4);
                cTime.setCellValue(rec.getCheckedInAt() != null ? rec.getCheckedInAt().format(DATE_FORMAT) : "—");
                cTime.setCellStyle(cellStyle);

                org.apache.poi.ss.usermodel.Cell cNote = row.createCell(5);
                cNote.setCellValue(buildVietnameseNote(rec));
                cNote.setCellStyle(cellStyle);
            }

            // Summary footer
            rowIdx++;
            Row rSum1 = sheet.createRow(rowIdx++);
            rSum1.createCell(1).setCellValue("Tổng sinh viên: " + records.size());
            rSum1.createCell(3).setCellValue("Có mặt: " + presentCount + " | Trễ: " + lateCount);

            Row rSum2 = sheet.createRow(rowIdx++);
            rSum2.createCell(1).setCellValue("Có phép: " + excusedCount);
            rSum2.createCell(3).setCellValue("Vắng KP: " + unexcusedCount);

            // Freeze pane below header
            sheet.createFreezePane(0, 8);

            // Auto-size columns
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
                sheet.setColumnWidth(i, Math.max(sheet.getColumnWidth(i) + 1024, 3200));
            }

            workbook.write(bos);
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi xuất file Excel R1: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file Excel: " + e.getMessage());
        }
    }

    // --- DOCX ---
    private byte[] exportDocx(
            AttendanceSession session,
            CourseSection cs,
            Subject subject,
            ClassGroup classGroup,
            Faculty faculty,
            User teacher,
            List<AttendanceRecord> records
    ) {
        try (XWPFDocument doc = new XWPFDocument();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {

            // Header Title
            XWPFParagraph pTitle = doc.createParagraph();
            pTitle.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rTitle = pTitle.createRun();
            rTitle.setText("BẢNG ĐIỂM DANH BUỔI HỌC");
            rTitle.setBold(true);
            rTitle.setFontSize(16);

            XWPFParagraph pSub = doc.createParagraph();
            pSub.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rSub = pSub.createRun();
            rSub.setText("Buổi " + session.getSessionNo() + ": " + (session.getTitle() != null ? session.getTitle() : ""));
            rSub.setFontSize(13);
            rSub.setBold(true);

            // Status note
            XWPFParagraph pStatus = doc.createParagraph();
            pStatus.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rStatus = pStatus.createRun();
            rStatus.setText("FINALIZED".equals(session.getStatus()) ? "[BẢN CHÍNH THỨC]" : "[BẢN TẠM TÍNH]");
            rStatus.setItalic(true);
            rStatus.setFontSize(11);

            // Info
            XWPFParagraph pInfo = doc.createParagraph();
            XWPFRun rInfo = pInfo.createRun();
            rInfo.setText("Khoa: " + (faculty != null ? faculty.getName() : "—") + "\t\tLớp: " + (classGroup != null ? classGroup.getName() : "—"));
            rInfo.addBreak();
            rInfo.setText("Môn: " + (subject != null ? subject.getName() : "—") + "\t\tHọc kỳ: " + cs.getTerm());
            rInfo.addBreak();
            rInfo.setText("Giảng viên: " + (teacher != null ? teacher.getFullName() : "—") + "\t\tThời gian: " + (session.getOpenedAt() != null ? session.getOpenedAt().format(DATE_FORMAT) : "—"));
            rInfo.setFontSize(11);

            // Table
            XWPFTable table = doc.createTable();
            table.setWidth("100%");

            // Header row
            XWPFTableRow headerRow = table.getRow(0);
            String[] headers = {"STT", "MSSV", "Họ và tên", "Trạng thái", "Thời gian", "Ghi chú"};
            for (int i = 0; i < headers.length; i++) {
                XWPFTableCell cell = (i == 0) ? headerRow.getCell(0) : headerRow.addNewTableCell();
                cell.setText(headers[i]);
                cell.setColor("EAEAEA");
            }

            int stt = 1;
            int presentCount = 0;
            int lateCount = 0;
            int excusedCount = 0;
            int unexcusedCount = 0;

            for (AttendanceRecord rec : records) {
                XWPFTableRow row = table.createRow();
                row.getCell(0).setText(String.valueOf(stt++));
                row.getCell(1).setText(rec.getStudentCode());
                row.getCell(2).setText(rec.getFullName());

                String label;
                switch (rec.getStatus()) {
                    case "PRESENT" -> { label = "Có mặt"; presentCount++; }
                    case "LATE" -> { label = "Đi trễ"; lateCount++; }
                    case "EXCUSED" -> { label = "Có phép"; excusedCount++; }
                    default -> { label = "Vắng KP"; unexcusedCount++; }
                }
                row.getCell(3).setText(label);
                row.getCell(4).setText(rec.getCheckedInAt() != null ? rec.getCheckedInAt().format(DATE_FORMAT) : "—");
                row.getCell(5).setText(buildVietnameseNote(rec));
            }

            // Summary
            XWPFParagraph pSum = doc.createParagraph();
            pSum.setSpacingBefore(300);
            XWPFRun rSum = pSum.createRun();
            rSum.setText("Tổng kết: Có mặt: " + presentCount + " | Đi trễ: " + lateCount + " | Có phép: " + excusedCount + " | Vắng KP: " + unexcusedCount);
            rSum.setBold(true);

            // Signature
            XWPFParagraph pSig = doc.createParagraph();
            pSig.setAlignment(ParagraphAlignment.RIGHT);
            pSig.setSpacingBefore(400);
            XWPFRun rSig = pSig.createRun();
            rSig.setText("Giảng viên phụ trách\n\n\n\n");
            rSig.setText(teacher != null ? teacher.getFullName() : "");
            rSig.setBold(true);

            doc.write(bos);
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi xuất file Word R1: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file Word: " + e.getMessage());
        }
    }

    // --- PDF ---
    private byte[] exportPdf(
            AttendanceSession session,
            CourseSection cs,
            Subject subject,
            ClassGroup classGroup,
            Faculty faculty,
            User teacher,
            List<AttendanceRecord> records
    ) {
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(document, bos);
            document.open();

            Font fontTitle = pdfFontService.getBold(16);
            Font fontSub = pdfFontService.getItalic(11);
            Font fontHeader = pdfFontService.getBold(10);
            Font fontCell = pdfFontService.getRegular(10);
            Font fontBold = pdfFontService.getBold(10);

            // Title
            Paragraph pTitle = new Paragraph("BẢNG ĐIỂM DANH BUỔI HỌC", fontTitle);
            pTitle.setAlignment(Element.ALIGN_CENTER);
            document.add(pTitle);

            Paragraph pSub = new Paragraph("Buổi " + session.getSessionNo() + ": " + (session.getTitle() != null ? session.getTitle() : ""), fontBold);
            pSub.setAlignment(Element.ALIGN_CENTER);
            document.add(pSub);

            String statusNotice = "FINALIZED".equals(session.getStatus()) ? "[BẢN CHÍNH THỨC]" : "[BẢN TẠM TÍNH (CHƯA CHỐT)]";
            Paragraph pNotice = new Paragraph(statusNotice, fontSub);
            pNotice.setAlignment(Element.ALIGN_CENTER);
            pNotice.setSpacingAfter(12);
            document.add(pNotice);

            // Info table
            PdfPTable infoTable = new PdfPTable(2);
            infoTable.setWidthPercentage(100);
            infoTable.setSpacingAfter(14);

            addInfoCell(infoTable, "Khoa: " + (faculty != null ? faculty.getName() : "—"), fontCell);
            addInfoCell(infoTable, "Môn: " + (subject != null ? subject.getName() : "—"), fontCell);
            addInfoCell(infoTable, "Lớp: " + (classGroup != null ? classGroup.getName() : "—"), fontCell);
            addInfoCell(infoTable, "Học kỳ: " + cs.getTerm(), fontCell);
            addInfoCell(infoTable, "Giảng viên: " + (teacher != null ? teacher.getFullName() : "—"), fontCell);
            addInfoCell(infoTable, "Thời gian: " + (session.getOpenedAt() != null ? session.getOpenedAt().format(DATE_FORMAT) : "—"), fontCell);
            document.add(infoTable);

            // Data Table
            PdfPTable table = new PdfPTable(new float[]{8, 18, 34, 16, 18, 16});
            table.setWidthPercentage(100);

            String[] headers = {"STT", "MSSV", "Họ và tên", "Trạng thái", "Thời gian", "Ghi chú"};
            for (String h : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(h, fontHeader));
                cell.setBackgroundColor(new Color(230, 235, 245));
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                cell.setPadding(5);
                table.addCell(cell);
            }

            int stt = 1;
            int presentCount = 0;
            int lateCount = 0;
            int excusedCount = 0;
            int unexcusedCount = 0;

            for (AttendanceRecord rec : records) {
                PdfPCell cStt = new PdfPCell(new Phrase(String.valueOf(stt++), fontCell));
                cStt.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cStt);

                PdfPCell cCode = new PdfPCell(new Phrase(rec.getStudentCode(), fontBold));
                table.addCell(cCode);

                PdfPCell cName = new PdfPCell(new Phrase(rec.getFullName(), fontCell));
                table.addCell(cName);

                String label;
                Color statusBg = Color.WHITE;
                switch (rec.getStatus()) {
                    case "PRESENT" -> { label = "Có mặt"; statusBg = new Color(220, 245, 220); presentCount++; }
                    case "LATE" -> { label = "Đi trễ"; statusBg = new Color(255, 238, 204); lateCount++; }
                    case "EXCUSED" -> { label = "Có phép"; statusBg = new Color(225, 240, 255); excusedCount++; }
                    default -> { label = "Vắng KP"; statusBg = new Color(255, 225, 225); unexcusedCount++; }
                }
                PdfPCell cStatus = new PdfPCell(new Phrase(label, fontCell));
                cStatus.setBackgroundColor(statusBg);
                cStatus.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cStatus);

                PdfPCell cTime = new PdfPCell(new Phrase(rec.getCheckedInAt() != null ? rec.getCheckedInAt().format(DATE_FORMAT) : "—", fontCell));
                cTime.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cTime);

                PdfPCell cNote = new PdfPCell(new Phrase(buildVietnameseNote(rec), fontCell));
                table.addCell(cNote);
            }

            document.add(table);

            // Summary
            Paragraph pSum = new Paragraph(
                    "Tổng kết: Có mặt: " + presentCount + " | Đi trễ: " + lateCount + " | Có phép: " + excusedCount + " | Vắng KP: " + unexcusedCount,
                    fontBold
            );
            pSum.setSpacingBefore(12);
            document.add(pSum);

            // Teacher signature
            Paragraph pSig = new Paragraph("Giảng viên phụ trách\n\n\n" + (teacher != null ? teacher.getFullName() : ""), fontBold);
            pSig.setAlignment(Element.ALIGN_RIGHT);
            pSig.setSpacingBefore(20);
            document.add(pSig);

            document.close();
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi xuất file PDF R1: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file PDF: " + e.getMessage());
        }
    }

    private void addInfoCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPadding(3);
        table.addCell(cell);
    }

    /**
     * R11.9: Nhãn trạng thái khuôn mặt và cờ vị trí/thiết bị bằng tiếng Việt trong báo cáo R1.
     * TUYỆT ĐỐI KHÔNG xuất ảnh, vector hoặc điểm số (face_score).
     */
    public static String buildVietnameseNote(AttendanceRecord rec) {
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (rec.getNote() != null && !rec.getNote().isBlank()) {
            parts.add(rec.getNote().trim());
        }
        String faceLabel = formatFaceStatusLabel(rec.getFaceStatus());
        if (!faceLabel.isEmpty()) {
            parts.add(faceLabel);
        }
        if (rec.getFlags() != null && !rec.getFlags().isBlank()) {
            for (String f : rec.getFlags().split(",")) {
                String clean = f.trim();
                String flagLabel = switch (clean) {
                    case "OUT_OF_RANGE_NEAR" -> "Hơi xa phòng";
                    case "OUT_OF_RANGE" -> "Ngoài vùng GPS";
                    case "LOW_ACCURACY" -> "GPS sai số cao";
                    case "NO_GPS" -> "Thiếu GPS";
                    case "DESKTOP_NO_GPS" -> "Máy tính bàn";
                    case "DEVICE_DUP" -> "Trùng thiết bị SV khác";
                    case "DEVICE_CONFLICT" -> "Đổi thiết bị trong buổi";
                    case "NEW_DEVICE" -> "Thiết bị mới";
                    case "NOT_IN_ROSTER" -> "Rút khỏi danh sách lớp";
                    default -> "";
                };
                if (!flagLabel.isEmpty() && !parts.contains(flagLabel)) {
                    parts.add(flagLabel);
                }
            }
        }
        return String.join("; ", parts);
    }

    public static String formatFaceStatusLabel(String faceStatus) {
        if (faceStatus == null) return "";
        return switch (faceStatus.trim().toUpperCase()) {
            case "ENROLLED" -> "Đã đăng ký KM";
            case "VERIFIED" -> "Khớp KM";
            case "MISMATCH" -> "Chờ GV xác nhận KM";
            case "MISSING" -> "Không chụp được KM";
            case "EXEMPT" -> "Miễn KM";
            default -> "";
        };
    }
}
