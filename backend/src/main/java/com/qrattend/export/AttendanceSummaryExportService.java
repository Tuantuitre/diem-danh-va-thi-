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
import com.qrattend.attendance.*;
import com.qrattend.attendance.dto.PublicAttendanceDtos.AttendanceSummaryResponse;
import com.qrattend.attendance.dto.PublicAttendanceDtos.StudentAttendanceSummaryDto;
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
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STPageOrientation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.util.*;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AttendanceSummaryExportService {

    private final CourseSectionRepository courseSectionRepository;
    private final AttendanceSessionRepository attendanceSessionRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final SubjectRepository subjectRepository;
    private final ClassGroupRepository classGroupRepository;
    private final FacultyRepository facultyRepository;
    private final UserRepository userRepository;
    private final AttendanceScoreService attendanceScoreService;
    private final PdfFontService pdfFontService;

    public record ExportResult(byte[] bytes, String fileName, ExportFormat format) {}

    @Transactional(readOnly = true)
    public ExportResult exportSummary(Long courseSectionId, ExportFormat format, Long teacherId) {
        CourseSection cs = courseSectionRepository.findById(courseSectionId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần có ID: " + courseSectionId));

        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền xuất dữ liệu lớp học phần của giảng viên khác");
        }

        Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
        ClassGroup classGroup = classGroupRepository.findById(cs.getClassId()).orElse(null);
        Faculty faculty = classGroup != null && classGroup.getFacultyId() != null
                ? facultyRepository.findById(classGroup.getFacultyId()).orElse(null)
                : null;
        User teacher = userRepository.findById(cs.getTeacherId()).orElse(null);

        AttendanceSummaryResponse summary = attendanceScoreService.calculateSummary(cs);

        // Load finalized sessions to construct the matrix columns
        List<AttendanceSession> sessions = attendanceSessionRepository
                .findByCourseSectionIdAndStatusAndDeletedAtIsNull(cs.getId(), "FINALIZED");
        sessions.sort(Comparator.comparingInt(AttendanceSession::getSessionNo));

        // Load all records mapped by sessionId + studentCode
        Map<String, String> statusMatrix = new HashMap<>(); // key: sessionId_studentCode
        if (!sessions.isEmpty()) {
            List<Long> sessionIds = sessions.stream().map(AttendanceSession::getId).toList();
            List<AttendanceRecord> records = attendanceRecordRepository.findBySessionIdIn(sessionIds);
            for (AttendanceRecord r : records) {
                statusMatrix.put(r.getSessionId() + "_" + r.getStudentCode().toUpperCase(), r.getStatus());
            }
        }

        String safeSubject = ExportUtil.toSafeFileName(subject != null ? subject.getName() : "Mon");
        String safeClass = ExportUtil.toSafeFileName(classGroup != null ? classGroup.getCode() : "Lop");
        String fileName = "TongHopChuyenCan_" + safeSubject + "_" + safeClass + "." + format.getExtension();

        byte[] fileBytes;
        switch (format) {
            case XLSX -> fileBytes = exportXlsx(cs, subject, classGroup, faculty, teacher, summary, sessions, statusMatrix);
            case DOCX -> fileBytes = exportDocx(cs, subject, classGroup, faculty, teacher, summary, sessions, statusMatrix);
            case PDF -> fileBytes = exportPdf(cs, subject, classGroup, faculty, teacher, summary, sessions, statusMatrix);
            default -> fileBytes = exportXlsx(cs, subject, classGroup, faculty, teacher, summary, sessions, statusMatrix);
        }

        return new ExportResult(fileBytes, fileName, format);
    }

    // --- XLSX ---
    private byte[] exportXlsx(
            CourseSection cs,
            Subject subject,
            ClassGroup classGroup,
            Faculty faculty,
            User teacher,
            AttendanceSummaryResponse summary,
            List<AttendanceSession> sessions,
            Map<String, String> statusMatrix
    ) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {

            org.apache.poi.ss.usermodel.Sheet sheet = workbook.createSheet("TongHopChuyenCan");
            sheet.setDisplayGridlines(true);

            CellStyle titleStyle = workbook.createCellStyle();
            XSSFFont titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 15);
            titleFont.setColor(IndexedColors.DARK_BLUE.getIndex());
            titleStyle.setFont(titleFont);

            CellStyle headerStyle = workbook.createCellStyle();
            XSSFFont hFont = workbook.createFont();
            hFont.setBold(true);
            hFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(hFont);
            headerStyle.setFillForegroundColor(IndexedColors.ROYAL_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            headerStyle.setBorderBottom(BorderStyle.THIN);
            headerStyle.setBorderTop(BorderStyle.THIN);
            headerStyle.setBorderLeft(BorderStyle.THIN);
            headerStyle.setBorderRight(BorderStyle.THIN);

            CellStyle cellStyle = workbook.createCellStyle();
            cellStyle.setBorderBottom(BorderStyle.THIN);
            cellStyle.setBorderTop(BorderStyle.THIN);
            cellStyle.setBorderLeft(BorderStyle.THIN);
            cellStyle.setBorderRight(BorderStyle.THIN);
            cellStyle.setAlignment(HorizontalAlignment.CENTER);

            CellStyle cellLeft = workbook.createCellStyle();
            cellLeft.cloneStyleFrom(cellStyle);
            cellLeft.setAlignment(HorizontalAlignment.LEFT);

            // Banned style (Red)
            CellStyle redStyle = workbook.createCellStyle();
            redStyle.cloneStyleFrom(cellStyle);
            redStyle.setFillForegroundColor(IndexedColors.CORAL.getIndex());
            redStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // Warning style (Yellow)
            CellStyle yellowStyle = workbook.createCellStyle();
            yellowStyle.cloneStyleFrom(cellStyle);
            yellowStyle.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
            yellowStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            // Title
            Row r0 = sheet.createRow(0);
            org.apache.poi.ss.usermodel.Cell c0 = r0.createCell(0);
            c0.setCellValue("BẢNG TỔNG HỢP CHUYÊN CẦN VÀ XÉT ĐIỀU KIỆN DỰ THI");
            c0.setCellStyle(titleStyle);

            // Metadata
            int rowIdx = 2;
            Row rMeta1 = sheet.createRow(rowIdx++);
            rMeta1.createCell(0).setCellValue("Môn học: " + (subject != null ? subject.getName() : "—") + " (" + (subject != null ? subject.getCode() : "") + ")");
            rMeta1.createCell(4).setCellValue("Lớp: " + (classGroup != null ? classGroup.getName() : "—"));

            Row rMeta2 = sheet.createRow(rowIdx++);
            rMeta2.createCell(0).setCellValue("Giảng viên: " + (teacher != null ? teacher.getFullName() : "—"));
            rMeta2.createCell(4).setCellValue("Học kỳ: " + cs.getTerm() + " | Tổng buổi: " + cs.getTotalSessions() + " | Đã chốt: " + sessions.size());

            rowIdx++; // Blank

            // Table Header Row
            Row hRow = sheet.createRow(rowIdx++);
            int col = 0;
            hRow.createCell(col++).setCellValue("STT");
            hRow.createCell(col++).setCellValue("MSSV");
            hRow.createCell(col++).setCellValue("Họ và tên");

            for (AttendanceSession s : sessions) {
                hRow.createCell(col++).setCellValue("B" + s.getSessionNo());
            }

            hRow.createCell(col++).setCellValue("Trễ (L)");
            hRow.createCell(col++).setCellValue("Phép (E)");
            hRow.createCell(col++).setCellValue("Vắng KP (A)");
            hRow.createCell(col++).setCellValue("Điểm trừ");
            hRow.createCell(col++).setCellValue("Điểm CC");
            hRow.createCell(col++).setCellValue("Cảnh báo");
            hRow.createCell(col++).setCellValue("Cấm thi");

            int totalCols = col;
            for (int i = 0; i < totalCols; i++) {
                hRow.getCell(i).setCellStyle(headerStyle);
            }

            int stt = 1;
            for (StudentAttendanceSummaryDto s : summary.getStudents()) {
                Row row = sheet.createRow(rowIdx++);
                CellStyle rowBase = s.isExamBanned() ? redStyle : (s.getWarningLevel().equals("YELLOW") ? yellowStyle : cellStyle);
                CellStyle rowLeft = s.isExamBanned() ? redStyle : (s.getWarningLevel().equals("YELLOW") ? yellowStyle : cellLeft);

                int cIdx = 0;
                org.apache.poi.ss.usermodel.Cell cStt = row.createCell(cIdx++);
                cStt.setCellValue(stt++);
                cStt.setCellStyle(rowBase);

                org.apache.poi.ss.usermodel.Cell cCode = row.createCell(cIdx++);
                cCode.setCellValue(s.getStudentCode());
                cCode.setCellStyle(rowLeft);

                org.apache.poi.ss.usermodel.Cell cName = row.createCell(cIdx++);
                cName.setCellValue(s.getFullName() + (s.isGuest() ? " (*)" : ""));
                cName.setCellStyle(rowLeft);

                // Matrix sessions
                for (AttendanceSession sess : sessions) {
                    org.apache.poi.ss.usermodel.Cell cSess = row.createCell(cIdx++);
                    String st = statusMatrix.get(sess.getId() + "_" + s.getStudentCode().toUpperCase());
                    String sym = switch (st != null ? st : "") {
                        case "PRESENT" -> "P";
                        case "LATE" -> "L";
                        case "EXCUSED" -> "E";
                        case "UNEXCUSED" -> "A";
                        default -> "—";
                    };
                    cSess.setCellValue(sym);
                    cSess.setCellStyle(rowBase);
                }

                org.apache.poi.ss.usermodel.Cell cLate = row.createCell(cIdx++);
                cLate.setCellValue(s.getLateCount());
                cLate.setCellStyle(rowBase);

                org.apache.poi.ss.usermodel.Cell cExc = row.createCell(cIdx++);
                cExc.setCellValue(s.getExcusedCount());
                cExc.setCellStyle(rowBase);

                org.apache.poi.ss.usermodel.Cell cUnexc = row.createCell(cIdx++);
                cUnexc.setCellValue(s.getUnexcusedCount());
                cUnexc.setCellStyle(rowBase);

                org.apache.poi.ss.usermodel.Cell cPen = row.createCell(cIdx++);
                cPen.setCellValue(s.getPenaltyTotal().doubleValue());
                cPen.setCellStyle(rowBase);

                org.apache.poi.ss.usermodel.Cell cScore = row.createCell(cIdx++);
                cScore.setCellValue(s.getAttendanceScore().doubleValue());
                cScore.setCellStyle(rowBase);

                org.apache.poi.ss.usermodel.Cell cWarn = row.createCell(cIdx++);
                String warnLabel = switch (s.getWarningLevel()) {
                    case "RED" -> "ĐỎ";
                    case "YELLOW" -> "VÀNG";
                    default -> "XANH";
                };
                cWarn.setCellValue(warnLabel);
                cWarn.setCellStyle(rowBase);

                org.apache.poi.ss.usermodel.Cell cBan = row.createCell(cIdx++);
                String banLabel = s.isExamBanned() ? "CẤM THI" : (s.getBanOverrideReason() != null ? "Đặc cách" : "Được thi");
                cBan.setCellValue(banLabel);
                cBan.setCellStyle(rowBase);
            }

            // Legend notes at bottom
            rowIdx += 2;
            Row rLeg1 = sheet.createRow(rowIdx++);
            rLeg1.createCell(0).setCellValue("Chú thích ký hiệu: P = Có mặt; L = Đi muộn (-0.5đ); E = Nghỉ có phép (-0.5đ); A = Nghỉ không phép (-1.0đ). (*) Sinh viên vãng lai.");

            Row rLeg2 = sheet.createRow(rowIdx++);
            rLeg2.createCell(0).setCellValue("Quy chế: Giới hạn vắng không phép tối đa " + cs.getMaxAbsentPercent() + "% (" + Math.floor(cs.getTotalSessions() * cs.getMaxAbsentPercent().doubleValue() / 100) + " buổi). Vượt mức sẽ bị CẤM THI.");

            // Freeze columns STT, MSSV, Name
            sheet.createFreezePane(3, 5);

            for (int i = 0; i < totalCols; i++) {
                sheet.autoSizeColumn(i);
                sheet.setColumnWidth(i, Math.max(sheet.getColumnWidth(i) + 512, 2400));
            }

            workbook.write(bos);
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi xuất file Excel R2: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file Excel: " + e.getMessage());
        }
    }

    // --- DOCX ---
    private byte[] exportDocx(
            CourseSection cs,
            Subject subject,
            ClassGroup classGroup,
            Faculty faculty,
            User teacher,
            AttendanceSummaryResponse summary,
            List<AttendanceSession> sessions,
            Map<String, String> statusMatrix
    ) {
        try (XWPFDocument doc = new XWPFDocument();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {

            // Set page orientation to Landscape
            CTSectPr sectPr = doc.getDocument().getBody().addNewSectPr();
            CTPageSz pageSz = sectPr.addNewPgSz();
            pageSz.setOrient(STPageOrientation.LANDSCAPE);
            pageSz.setW(BigInteger.valueOf(16840)); // A4 height as width (297mm)
            pageSz.setH(BigInteger.valueOf(11900)); // A4 width as height (210mm)

            XWPFParagraph pTitle = doc.createParagraph();
            pTitle.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rTitle = pTitle.createRun();
            rTitle.setText("BẢNG TỔNG HỢP CHUYÊN CẦN VÀ XÉT ĐIỀU KIỆN DỰ THI");
            rTitle.setBold(true);
            rTitle.setFontSize(14);

            XWPFParagraph pMeta = doc.createParagraph();
            XWPFRun rMeta = pMeta.createRun();
            rMeta.setText("Môn: " + (subject != null ? subject.getName() : "—") + "\tLớp: " + (classGroup != null ? classGroup.getName() : "—") + "\tHọc kỳ: " + cs.getTerm() + "\tGiảng viên: " + (teacher != null ? teacher.getFullName() : "—"));
            rMeta.setFontSize(10);

            // Table
            XWPFTable table = doc.createTable();
            table.setWidth("100%");

            XWPFTableRow hRow = table.getRow(0);
            int col = 0;
            addDocxHeaderCell(hRow, col++, "STT");
            addDocxHeaderCell(hRow, col++, "MSSV");
            addDocxHeaderCell(hRow, col++, "Họ và tên");

            for (AttendanceSession s : sessions) {
                addDocxHeaderCell(hRow, col++, "B" + s.getSessionNo());
            }

            addDocxHeaderCell(hRow, col++, "Trễ");
            addDocxHeaderCell(hRow, col++, "Phép");
            addDocxHeaderCell(hRow, col++, "Vắng");
            addDocxHeaderCell(hRow, col++, "Điểm CC");
            addDocxHeaderCell(hRow, col++, "Cấm thi");

            int stt = 1;
            for (StudentAttendanceSummaryDto s : summary.getStudents()) {
                XWPFTableRow row = table.createRow();
                int c = 0;
                row.getCell(c++).setText(String.valueOf(stt++));
                row.getCell(c++).setText(s.getStudentCode());
                row.getCell(c++).setText(s.getFullName());

                for (AttendanceSession sess : sessions) {
                    String st = statusMatrix.get(sess.getId() + "_" + s.getStudentCode().toUpperCase());
                    String sym = switch (st != null ? st : "") {
                        case "PRESENT" -> "P";
                        case "LATE" -> "L";
                        case "EXCUSED" -> "E";
                        case "UNEXCUSED" -> "A";
                        default -> "—";
                    };
                    row.getCell(c++).setText(sym);
                }

                row.getCell(c++).setText(String.valueOf(s.getLateCount()));
                row.getCell(c++).setText(String.valueOf(s.getExcusedCount()));
                row.getCell(c++).setText(String.valueOf(s.getUnexcusedCount()));
                row.getCell(c++).setText(String.valueOf(s.getAttendanceScore()));
                row.getCell(c++).setText(s.isExamBanned() ? "CẤM THI" : "Được thi");
            }

            doc.write(bos);
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi xuất file Word R2: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file Word: " + e.getMessage());
        }
    }

    private void addDocxHeaderCell(XWPFTableRow row, int index, String text) {
        XWPFTableCell cell = (index == 0) ? row.getCell(0) : row.addNewTableCell();
        cell.setText(text);
        cell.setColor("EAEAEA");
    }

    // --- PDF ---
    private byte[] exportPdf(
            CourseSection cs,
            Subject subject,
            ClassGroup classGroup,
            Faculty faculty,
            User teacher,
            AttendanceSummaryResponse summary,
            List<AttendanceSession> sessions,
            Map<String, String> statusMatrix
    ) {
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            // Landscape A4
            Document document = new Document(PageSize.A4.rotate(), 24, 24, 24, 24);
            PdfWriter.getInstance(document, bos);
            document.open();

            Font fontTitle = pdfFontService.getBold(14);
            Font fontMeta = pdfFontService.getRegular(9);
            Font fontHeader = pdfFontService.getBold(8);
            Font fontCell = pdfFontService.getRegular(8);
            Font fontBold = pdfFontService.getBold(8);

            Paragraph pTitle = new Paragraph("BẢNG TỔNG HỢP CHUYÊN CẦN VÀ XÉT ĐIỀU KIỆN DỰ THI", fontTitle);
            pTitle.setAlignment(Element.ALIGN_CENTER);
            document.add(pTitle);

            Paragraph pMeta = new Paragraph(
                    "Môn: " + (subject != null ? subject.getName() : "—") +
                            " | Lớp: " + (classGroup != null ? classGroup.getName() : "—") +
                            " | Học kỳ: " + cs.getTerm() +
                            " | Giảng viên: " + (teacher != null ? teacher.getFullName() : "—") +
                            " | Tổng buổi: " + cs.getTotalSessions() + " (Đã chốt: " + sessions.size() + ")",
                    fontMeta
            );
            pMeta.setAlignment(Element.ALIGN_CENTER);
            pMeta.setSpacingAfter(10);
            document.add(pMeta);

            int fixedColCount = 8; // STT, MSSV, Ten, Tre, Phep, Vang, DiemCC, CamThi
            int totalCols = fixedColCount + sessions.size();
            PdfPTable table = new PdfPTable(totalCols);
            table.setWidthPercentage(100);

            // Headers
            addPdfHeaderCell(table, "STT", fontHeader);
            addPdfHeaderCell(table, "MSSV", fontHeader);
            addPdfHeaderCell(table, "Họ và tên", fontHeader);
            for (AttendanceSession s : sessions) {
                addPdfHeaderCell(table, "B" + s.getSessionNo(), fontHeader);
            }
            addPdfHeaderCell(table, "Trễ", fontHeader);
            addPdfHeaderCell(table, "Phép", fontHeader);
            addPdfHeaderCell(table, "Vắng", fontHeader);
            addPdfHeaderCell(table, "Điểm", fontHeader);
            addPdfHeaderCell(table, "Cấm thi", fontHeader);

            int stt = 1;
            for (StudentAttendanceSummaryDto s : summary.getStudents()) {
                Color rowBg = s.isExamBanned() ? new Color(255, 215, 215) : (s.getWarningLevel().equals("YELLOW") ? new Color(255, 250, 205) : Color.WHITE);

                addPdfBodyCell(table, String.valueOf(stt++), fontCell, rowBg, Element.ALIGN_CENTER);
                addPdfBodyCell(table, s.getStudentCode(), fontBold, rowBg, Element.ALIGN_LEFT);
                addPdfBodyCell(table, s.getFullName(), fontCell, rowBg, Element.ALIGN_LEFT);

                for (AttendanceSession sess : sessions) {
                    String st = statusMatrix.get(sess.getId() + "_" + s.getStudentCode().toUpperCase());
                    String sym = switch (st != null ? st : "") {
                        case "PRESENT" -> "P";
                        case "LATE" -> "L";
                        case "EXCUSED" -> "E";
                        case "UNEXCUSED" -> "A";
                        default -> "—";
                    };
                    addPdfBodyCell(table, sym, fontCell, rowBg, Element.ALIGN_CENTER);
                }

                addPdfBodyCell(table, String.valueOf(s.getLateCount()), fontCell, rowBg, Element.ALIGN_CENTER);
                addPdfBodyCell(table, String.valueOf(s.getExcusedCount()), fontCell, rowBg, Element.ALIGN_CENTER);
                addPdfBodyCell(table, String.valueOf(s.getUnexcusedCount()), fontCell, rowBg, Element.ALIGN_CENTER);
                addPdfBodyCell(table, String.valueOf(s.getAttendanceScore()), fontBold, rowBg, Element.ALIGN_CENTER);

                String banText = s.isExamBanned() ? "CẤM THI" : "Được thi";
                addPdfBodyCell(table, banText, fontBold, rowBg, Element.ALIGN_CENTER);
            }

            document.add(table);

            Paragraph pNotes = new Paragraph(
                    "Ký hiệu: P = Có mặt; L = Đi muộn (-0.5); E = Nghỉ có phép (-0.5); A = Nghỉ không phép (-1.0). " +
                            "Quy chế: Giới hạn vắng " + cs.getMaxAbsentPercent() + "%. Vượt mức quy định sẽ bị CẤM THI.",
                    pdfFontService.getItalic(8)
            );
            pNotes.setSpacingBefore(8);
            document.add(pNotes);

            document.close();
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi xuất file PDF R2: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file PDF: " + e.getMessage());
        }
    }

    private void addPdfHeaderCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(new Color(230, 235, 245));
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        cell.setPadding(3);
        table.addCell(cell);
    }

    private void addPdfBodyCell(PdfPTable table, String text, Font font, Color bg, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(bg);
        cell.setHorizontalAlignment(align);
        cell.setPadding(3);
        table.addCell(cell);
    }
}
