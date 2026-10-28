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
import com.qrattend.attempt.*;
import com.qrattend.catalog.*;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.exam.*;
import com.qrattend.user.User;
import com.qrattend.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExamReportExportService {

    private final ExamRepository examRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final ExamEventRepository examEventRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final SubjectRepository subjectRepository;
    private final ClassGroupRepository classGroupRepository;
    private final FacultyRepository facultyRepository;
    private final UserRepository userRepository;
    private final PdfFontService pdfFontService;

    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    public record ExportResult(byte[] bytes, String fileName, ExportFormat format) {}

    // =========================================================================
    // R3 — KẾT QUẢ BÀI THI
    // =========================================================================

    @Transactional(readOnly = true)
    public ExportResult exportExamResults(Long examId, ExportFormat format, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        CourseSection cs = courseSectionRepository.findById(exam.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần"));

        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền xuất dữ liệu bài thi của giảng viên khác");
        }

        Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
        ClassGroup classGroup = cs.getClassId() != null ? classGroupRepository.findById(cs.getClassId()).orElse(null) : null;
        Faculty faculty = classGroup != null && classGroup.getFacultyId() != null
                ? facultyRepository.findById(classGroup.getFacultyId()).orElse(null)
                : null;
        User teacher = userRepository.findById(cs.getTeacherId()).orElse(null);

        List<ExamAttempt> attempts = examAttemptRepository.findByExamIdOrderByStudentCodeAsc(examId);
        List<ExamEvent> events = examEventRepository.findByExamIdOrderByServerTsAsc(examId);

        String safeSubject = ExportUtil.toSafeFileName(subject != null ? subject.getName() : "MonHoc");
        String safeClass = ExportUtil.toSafeFileName(classGroup != null ? classGroup.getCode() : "Lop");
        String safeTitle = ExportUtil.toSafeFileName(exam.getTitle());
        String dateStr = exam.getCreatedAt() != null ? exam.getCreatedAt().format(DAY_FORMAT) : "20261024";

        String baseName = "KetQuaThi_" + safeSubject + "_" + safeClass + "_" + safeTitle + "_" + dateStr;
        String fileName = baseName + "." + format.getExtension();

        byte[] fileBytes;
        switch (format) {
            case XLSX -> fileBytes = exportR3Xlsx(exam, cs, subject, classGroup, faculty, teacher, attempts, events);
            case DOCX -> fileBytes = exportR3Docx(exam, cs, subject, classGroup, faculty, teacher, attempts, events);
            case PDF -> fileBytes = exportR3Pdf(exam, cs, subject, classGroup, faculty, teacher, attempts, events);
            default -> fileBytes = exportR3Xlsx(exam, cs, subject, classGroup, faculty, teacher, attempts, events);
        }

        return new ExportResult(fileBytes, fileName, format);
    }

    private byte[] exportR3Xlsx(
            Exam exam,
            CourseSection cs,
            Subject subject,
            ClassGroup classGroup,
            Faculty faculty,
            User teacher,
            List<ExamAttempt> attempts,
            List<ExamEvent> events
    ) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {

            Sheet sheet1 = workbook.createSheet("Ket_qua_bai_thi");
            sheet1.setDisplayGridlines(true);

            // Styles
            CellStyle titleStyle = workbook.createCellStyle();
            XSSFFont titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 16);
            titleFont.setColor(IndexedColors.DARK_BLUE.getIndex());
            titleStyle.setFont(titleFont);
            titleStyle.setAlignment(HorizontalAlignment.CENTER);

            CellStyle statusStyle = workbook.createCellStyle();
            XSSFFont statusFont = workbook.createFont();
            statusFont.setItalic(true);
            statusFont.setColor(IndexedColors.GREY_50_PERCENT.getIndex());
            statusStyle.setFont(statusFont);
            statusStyle.setAlignment(HorizontalAlignment.CENTER);

            CellStyle boldHeaderStyle = workbook.createCellStyle();
            XSSFFont headerFont = workbook.createFont();
            headerFont.setBold(true);
            boldHeaderStyle.setFont(headerFont);
            boldHeaderStyle.setFillForegroundColor(IndexedColors.PALE_BLUE.getIndex());
            boldHeaderStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            boldHeaderStyle.setAlignment(HorizontalAlignment.CENTER);
            boldHeaderStyle.setBorderBottom(BorderStyle.THIN);
            boldHeaderStyle.setBorderTop(BorderStyle.THIN);
            boldHeaderStyle.setBorderLeft(BorderStyle.THIN);
            boldHeaderStyle.setBorderRight(BorderStyle.THIN);

            CellStyle cellStyle = workbook.createCellStyle();
            cellStyle.setBorderBottom(BorderStyle.THIN);
            cellStyle.setBorderTop(BorderStyle.THIN);
            cellStyle.setBorderLeft(BorderStyle.THIN);
            cellStyle.setBorderRight(BorderStyle.THIN);

            CellStyle centerCellStyle = workbook.createCellStyle();
            centerCellStyle.cloneStyleFrom(cellStyle);
            centerCellStyle.setAlignment(HorizontalAlignment.CENTER);

            // Title rows
            Row r0 = sheet1.createRow(0);
            Cell c0 = r0.createCell(0);
            c0.setCellValue("BẢNG KẾT QUẢ ĐÁNH GIÁ BÀI THI");
            c0.setCellStyle(titleStyle);
            sheet1.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, 9));

            Row r1 = sheet1.createRow(1);
            Cell c1 = r1.createCell(0);
            c1.setCellValue("FINALIZED".equals(exam.getStatus()) ? "[BẢN CHÍNH THỨC]" : "[BẢN NHÁP / TẠM TÍNH]");
            c1.setCellStyle(statusStyle);
            sheet1.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(1, 1, 0, 9));

            // Metadata rows
            int rowIdx = 3;
            Row meta1 = sheet1.createRow(rowIdx++);
            meta1.createCell(0).setCellValue("Bài thi: " + exam.getTitle());
            meta1.createCell(5).setCellValue("Khoa: " + (faculty != null ? faculty.getName() : "—"));

            Row meta2 = sheet1.createRow(rowIdx++);
            meta2.createCell(0).setCellValue("Môn học: " + (subject != null ? subject.getName() : "—"));
            meta2.createCell(5).setCellValue("Lớp: " + (classGroup != null ? classGroup.getCode() : "—"));

            Row meta3 = sheet1.createRow(rowIdx++);
            meta3.createCell(0).setCellValue("Học kỳ: " + cs.getTerm());
            meta3.createCell(5).setCellValue("Giảng viên: " + (teacher != null ? teacher.getFullName() : "—"));

            Row meta4 = sheet1.createRow(rowIdx++);
            meta4.createCell(0).setCellValue("Thời lượng: " + exam.getDurationMinutes() + " phút");
            meta4.createCell(5).setCellValue("Điểm tối đa: " + exam.getMaxScore());

            rowIdx++;

            // Data table header
            Row hRow = sheet1.createRow(rowIdx++);
            String[] headers = {"STT", "MSSV", "Họ và tên", "Giờ nộp", "Lý do nộp", "Điểm TN", "Điểm TL", "Tổng điểm", "Số vi phạm", "Trạng thái"};
            for (int i = 0; i < headers.length; i++) {
                Cell ch = hRow.createCell(i);
                ch.setCellValue(headers[i]);
                ch.setCellStyle(boldHeaderStyle);
            }

            int stt = 1;
            BigDecimal highest = BigDecimal.ZERO;
            BigDecimal lowest = new BigDecimal("100.0");
            BigDecimal sumTotal = BigDecimal.ZERO;
            int passCount = 0;
            int submittedCount = 0;

            for (ExamAttempt a : attempts) {
                Row row = sheet1.createRow(rowIdx++);
                row.createCell(0).setCellValue(stt++);
                row.getCell(0).setCellStyle(centerCellStyle);

                Cell cMssv = row.createCell(1);
                cMssv.setCellValue(a.getStudentCode());
                cMssv.setCellStyle(cellStyle);

                Cell cName = row.createCell(2);
                cName.setCellValue(a.getFullName());
                cName.setCellStyle(cellStyle);

                Cell cSubmit = row.createCell(3);
                cSubmit.setCellValue(a.getSubmittedAt() != null ? a.getSubmittedAt().format(DATE_TIME_FORMAT) : "—");
                cSubmit.setCellStyle(centerCellStyle);

                Cell cReason = row.createCell(4);
                cReason.setCellValue(a.getSubmitReason() != null ? a.getSubmitReason() : "—");
                cReason.setCellStyle(centerCellStyle);

                Cell cMcq = row.createCell(5);
                cMcq.setCellValue(a.getMcqScore() != null ? a.getMcqScore().toString() : "—");
                cMcq.setCellStyle(centerCellStyle);

                Cell cEssay = row.createCell(6);
                cEssay.setCellValue(a.getEssayScore() != null ? a.getEssayScore().toString() : "—");
                cEssay.setCellStyle(centerCellStyle);

                Cell cTotal = row.createCell(7);
                if (a.getTotalScore() != null) {
                    cTotal.setCellValue(a.getTotalScore().doubleValue());
                    BigDecimal sc = a.getTotalScore();
                    if (sc.compareTo(highest) > 0) highest = sc;
                    if (sc.compareTo(lowest) < 0) lowest = sc;
                    sumTotal = sumTotal.add(sc);
                    if (sc.compareTo(new BigDecimal("5.00")) >= 0) passCount++;
                    submittedCount++;
                } else {
                    cTotal.setCellValue("—");
                }
                cTotal.setCellStyle(centerCellStyle);

                Cell cViolations = row.createCell(8);
                cViolations.setCellValue(a.getViolationCount() != null ? a.getViolationCount() : 0);
                cViolations.setCellStyle(centerCellStyle);

                Cell cStatus = row.createCell(9);
                String faceLbl = AttendanceSessionExportService.formatFaceStatusLabel(a.getFaceStatus());
                cStatus.setCellValue(faceLbl.isEmpty() ? a.getStatus() : (a.getStatus() + " (" + faceLbl + ")"));
                cStatus.setCellStyle(centerCellStyle);
            }

            // Statistics footer
            rowIdx++;
            Row statRow1 = sheet1.createRow(rowIdx++);
            statRow1.createCell(0).setCellValue("Tổng số thí sinh: " + attempts.size() + " (Đã nộp bài: " + submittedCount + ")");

            if (submittedCount > 0) {
                BigDecimal avg = sumTotal.divide(BigDecimal.valueOf(submittedCount), 2, RoundingMode.HALF_UP);
                double passRate = ((double) passCount / submittedCount) * 100.0;
                Row statRow2 = sheet1.createRow(rowIdx++);
                statRow2.createCell(0).setCellValue(String.format("Điểm cao nhất: %s | Điểm thấp nhất: %s | Điểm trung bình: %s | Tỷ lệ đạt (>= 5.0): %.1f%%",
                        highest, lowest, avg, passRate));
            }

            // Auto-size columns
            for (int i = 0; i < headers.length; i++) {
                sheet1.autoSizeColumn(i);
            }

            // Sheet 2: Nhật ký sự kiện & Vi phạm
            Sheet sheet2 = workbook.createSheet("Nhat_ky_vi_pham");
            sheet2.setDisplayGridlines(true);

            Row rEventsTitle = sheet2.createRow(0);
            Cell cEt = rEventsTitle.createCell(0);
            cEt.setCellValue("NHẬT KÝ SỰ KIỆN & VI PHẠM (EXAM EVENTS)");
            cEt.setCellStyle(titleStyle);
            sheet2.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, 7));

            Row ehRow = sheet2.createRow(2);
            String[] eHeaders = {"STT", "Attempt ID", "Loại sự kiện", "Mức độ", "Tính vi phạm", "Thời gian thiết bị", "Thời gian máy chủ", "Chi tiết"};
            for (int i = 0; i < eHeaders.length; i++) {
                Cell ch = ehRow.createCell(i);
                ch.setCellValue(eHeaders[i]);
                ch.setCellStyle(boldHeaderStyle);
            }

            int eStt = 1;
            int eRowIdx = 3;
            for (ExamEvent ev : events) {
                Row er = sheet2.createRow(eRowIdx++);
                er.createCell(0).setCellValue(eStt++);
                er.getCell(0).setCellStyle(centerCellStyle);

                er.createCell(1).setCellValue(ev.getAttemptId());
                er.getCell(1).setCellStyle(centerCellStyle);

                er.createCell(2).setCellValue(ev.getType());
                er.getCell(2).setCellStyle(cellStyle);

                er.createCell(3).setCellValue(ev.getSeverity());
                er.getCell(3).setCellStyle(centerCellStyle);

                er.createCell(4).setCellValue(Boolean.TRUE.equals(ev.getCounted()) ? "CÓ" : "KHÔNG");
                er.getCell(4).setCellStyle(centerCellStyle);

                er.createCell(5).setCellValue(ev.getClientTs() != null ? ev.getClientTs().format(DATE_TIME_FORMAT) : "—");
                er.getCell(5).setCellStyle(centerCellStyle);

                er.createCell(6).setCellValue(ev.getServerTs() != null ? ev.getServerTs().format(DATE_TIME_FORMAT) : "—");
                er.getCell(6).setCellStyle(centerCellStyle);

                er.createCell(7).setCellValue(ev.getMeta() != null ? ev.getMeta() : "");
                er.getCell(7).setCellStyle(cellStyle);
            }

            for (int i = 0; i < eHeaders.length; i++) {
                sheet2.autoSizeColumn(i);
            }

            workbook.write(bos);
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi xuất kết quả bài thi XLSX: ", e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file XLSX: " + e.getMessage());
        }
    }

    private byte[] exportR3Docx(
            Exam exam,
            CourseSection cs,
            Subject subject,
            ClassGroup classGroup,
            Faculty faculty,
            User teacher,
            List<ExamAttempt> attempts,
            List<ExamEvent> events
    ) {
        try (XWPFDocument doc = new XWPFDocument();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {

            // Title
            XWPFParagraph pTitle = doc.createParagraph();
            pTitle.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rTitle = pTitle.createRun();
            rTitle.setText("BẢNG KẾT QUẢ ĐÁNH GIÁ BÀI THI");
            rTitle.setFontSize(16);
            rTitle.setBold(true);

            // Subtitle status
            XWPFParagraph pStatus = doc.createParagraph();
            pStatus.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rStatus = pStatus.createRun();
            rStatus.setText("FINALIZED".equals(exam.getStatus()) ? "[BẢN CHÍNH THỨC]" : "[BẢN NHÁP / TẠM TÍNH]");
            rStatus.setItalic(true);
            rStatus.setFontSize(11);

            // Metadata info
            XWPFParagraph pInfo = doc.createParagraph();
            XWPFRun rInfo = pInfo.createRun();
            rInfo.setText("Bài thi: " + exam.getTitle() + "\t\tKhoa: " + (faculty != null ? faculty.getName() : "—"));
            rInfo.addBreak();
            rInfo.setText("Môn: " + (subject != null ? subject.getName() : "—") + "\t\tLớp: " + (classGroup != null ? classGroup.getCode() : "—"));
            rInfo.addBreak();
            rInfo.setText("Giảng viên: " + (teacher != null ? teacher.getFullName() : "—") + "\t\tHọc kỳ: " + cs.getTerm());
            rInfo.addBreak();
            rInfo.setText("Thời lượng: " + exam.getDurationMinutes() + " phút\t\tĐiểm tối đa: " + exam.getMaxScore());
            rInfo.setFontSize(11);

            // Table
            XWPFTable table = doc.createTable();
            table.setWidth("100%");

            XWPFTableRow headerRow = table.getRow(0);
            String[] headers = {"STT", "MSSV", "Họ và tên", "Giờ nộp", "Điểm TN", "Điểm TL", "Tổng", "Vi phạm", "Trạng thái"};
            for (int i = 0; i < headers.length; i++) {
                XWPFTableCell cell = (i == 0) ? headerRow.getCell(0) : headerRow.addNewTableCell();
                cell.setText(headers[i]);
                cell.setColor("EAEAEA");
            }

            int stt = 1;
            for (ExamAttempt a : attempts) {
                XWPFTableRow row = table.createRow();
                row.getCell(0).setText(String.valueOf(stt++));
                row.getCell(1).setText(a.getStudentCode());
                row.getCell(2).setText(a.getFullName());
                row.getCell(3).setText(a.getSubmittedAt() != null ? a.getSubmittedAt().format(DATE_TIME_FORMAT) : "—");
                row.getCell(4).setText(a.getMcqScore() != null ? a.getMcqScore().toString() : "—");
                row.getCell(5).setText(a.getEssayScore() != null ? a.getEssayScore().toString() : "—");
                row.getCell(6).setText(a.getTotalScore() != null ? a.getTotalScore().toString() : "—");
                row.getCell(7).setText(String.valueOf(a.getViolationCount() != null ? a.getViolationCount() : 0));
                String faceLbl = AttendanceSessionExportService.formatFaceStatusLabel(a.getFaceStatus());
                row.getCell(8).setText(faceLbl.isEmpty() ? a.getStatus() : (a.getStatus() + " (" + faceLbl + ")"));
            }

            doc.write(bos);
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi xuất kết quả bài thi DOCX: ", e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file DOCX: " + e.getMessage());
        }
    }

    private byte[] exportR3Pdf(
            Exam exam,
            CourseSection cs,
            Subject subject,
            ClassGroup classGroup,
            Faculty faculty,
            User teacher,
            List<ExamAttempt> attempts,
            List<ExamEvent> events
    ) {
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4.rotate(), 20, 20, 20, 20);
            PdfWriter.getInstance(document, bos);
            document.open();

            Font fontTitle = pdfFontService.getBold(15);
            Font fontSub = pdfFontService.getItalic(10);
            Font fontHeader = pdfFontService.getBold(9);
            Font fontCell = pdfFontService.getRegular(9);
            Font fontBold = pdfFontService.getBold(9);

            Paragraph pTitle = new Paragraph("BẢNG KẾT QUẢ ĐÁNH GIÁ BÀI THI", fontTitle);
            pTitle.setAlignment(Element.ALIGN_CENTER);
            document.add(pTitle);

            String statusStr = "FINALIZED".equals(exam.getStatus()) ? "[BẢN CHÍNH THỨC]" : "[BẢN NHÁP / TẠM TÍNH]";
            Paragraph pSub = new Paragraph(statusStr, fontSub);
            pSub.setAlignment(Element.ALIGN_CENTER);
            pSub.setSpacingAfter(8);
            document.add(pSub);

            // Metadata info
            PdfPTable infoTable = new PdfPTable(2);
            infoTable.setWidthPercentage(100);
            infoTable.setSpacingAfter(10);

            addInfoCell(infoTable, "Bài thi: " + exam.getTitle(), fontCell);
            addInfoCell(infoTable, "Khoa: " + (faculty != null ? faculty.getName() : "—"), fontCell);
            addInfoCell(infoTable, "Môn học: " + (subject != null ? subject.getName() : "—"), fontCell);
            addInfoCell(infoTable, "Lớp: " + (classGroup != null ? classGroup.getCode() : "—"), fontCell);
            addInfoCell(infoTable, "Học kỳ: " + cs.getTerm(), fontCell);
            addInfoCell(infoTable, "Giảng viên: " + (teacher != null ? teacher.getFullName() : "—"), fontCell);
            addInfoCell(infoTable, "Thời lượng: " + exam.getDurationMinutes() + " phút", fontCell);
            addInfoCell(infoTable, "Điểm tối đa: " + exam.getMaxScore(), fontCell);
            document.add(infoTable);

            // Candidates Table
            PdfPTable table = new PdfPTable(new float[]{6, 14, 26, 16, 12, 10, 10, 10, 8, 12});
            table.setWidthPercentage(100);

            String[] headers = {"STT", "MSSV", "Họ và tên", "Giờ nộp", "Lý do", "Điểm TN", "Điểm TL", "Tổng", "Vi phạm", "Trạng thái"};
            for (String h : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(h, fontHeader));
                cell.setBackgroundColor(new Color(230, 235, 245));
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                cell.setPadding(4);
                table.addCell(cell);
            }

            int stt = 1;
            for (ExamAttempt a : attempts) {
                PdfPCell cStt = new PdfPCell(new Phrase(String.valueOf(stt++), fontCell));
                cStt.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cStt);

                PdfPCell cCode = new PdfPCell(new Phrase(a.getStudentCode(), fontBold));
                table.addCell(cCode);

                PdfPCell cName = new PdfPCell(new Phrase(a.getFullName(), fontCell));
                table.addCell(cName);

                PdfPCell cSubmit = new PdfPCell(new Phrase(a.getSubmittedAt() != null ? a.getSubmittedAt().format(DATE_TIME_FORMAT) : "—", fontCell));
                cSubmit.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cSubmit);

                PdfPCell cReason = new PdfPCell(new Phrase(a.getSubmitReason() != null ? a.getSubmitReason() : "—", fontCell));
                cReason.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cReason);

                PdfPCell cMcq = new PdfPCell(new Phrase(a.getMcqScore() != null ? a.getMcqScore().toString() : "—", fontCell));
                cMcq.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cMcq);

                PdfPCell cEssay = new PdfPCell(new Phrase(a.getEssayScore() != null ? a.getEssayScore().toString() : "—", fontCell));
                cEssay.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cEssay);

                PdfPCell cTotal = new PdfPCell(new Phrase(a.getTotalScore() != null ? a.getTotalScore().toString() : "—", fontBold));
                cTotal.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cTotal);

                PdfPCell cViolations = new PdfPCell(new Phrase(String.valueOf(a.getViolationCount() != null ? a.getViolationCount() : 0), fontCell));
                cViolations.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cViolations);

                String faceLbl = AttendanceSessionExportService.formatFaceStatusLabel(a.getFaceStatus());
                PdfPCell cStatus = new PdfPCell(new Phrase(faceLbl.isEmpty() ? a.getStatus() : (a.getStatus() + " (" + faceLbl + ")"), fontCell));
                cStatus.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(cStatus);
            }

            document.add(table);
            document.close();
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi xuất kết quả bài thi PDF: ", e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file PDF: " + e.getMessage());
        }
    }

    // =========================================================================
    // R4 — PHIẾU BÀI LÀM CHI TIẾT (PHÚC KHẢO)
    // =========================================================================

    @Transactional(readOnly = true)
    public ExportResult exportAttemptDetail(Long examId, Long attemptId, ExportFormat format, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));

        CourseSection cs = courseSectionRepository.findById(exam.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần"));

        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền xuất dữ liệu bài thi của giảng viên khác");
        }

        ExamAttempt attempt = examAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lượt thi"));

        if (!attempt.getExamId().equals(examId)) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Lượt thi không thuộc về bài thi này");
        }

        Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
        ClassGroup classGroup = cs.getClassId() != null ? classGroupRepository.findById(cs.getClassId()).orElse(null) : null;
        User teacher = userRepository.findById(cs.getTeacherId()).orElse(null);

        List<Question> questions = questionRepository.findByExamIdOrderByOrderNoAsc(examId);
        List<QuestionOption> options = questionOptionRepository.findByExamId(examId);
        Map<Long, List<QuestionOption>> optionsByQ = options.stream().collect(Collectors.groupingBy(QuestionOption::getQuestionId));

        List<AttemptAnswer> answers = attemptAnswerRepository.findByAttemptId(attemptId);
        Map<Long, AttemptAnswer> answerMap = answers.stream()
                .collect(Collectors.toMap(AttemptAnswer::getQuestionId, a -> a, (k1, k2) -> k1));

        String safeCode = ExportUtil.toSafeFileName(attempt.getStudentCode());
        String safeTitle = ExportUtil.toSafeFileName(exam.getTitle());
        String dateStr = attempt.getSubmittedAt() != null ? attempt.getSubmittedAt().format(DAY_FORMAT) : "20261024";

        String baseName = "PhucKhao_" + safeCode + "_" + safeTitle + "_" + dateStr;
        String fileName = baseName + "." + format.getExtension();

        byte[] fileBytes;
        switch (format) {
            case XLSX -> fileBytes = exportR4Xlsx(exam, cs, subject, classGroup, teacher, attempt, questions, optionsByQ, answerMap);
            case DOCX -> fileBytes = exportR4Docx(exam, cs, subject, classGroup, teacher, attempt, questions, optionsByQ, answerMap);
            case PDF -> fileBytes = exportR4Pdf(exam, cs, subject, classGroup, teacher, attempt, questions, optionsByQ, answerMap);
            default -> fileBytes = exportR4Xlsx(exam, cs, subject, classGroup, teacher, attempt, questions, optionsByQ, answerMap);
        }

        return new ExportResult(fileBytes, fileName, format);
    }

    private byte[] exportR4Xlsx(
            Exam exam,
            CourseSection cs,
            Subject subject,
            ClassGroup classGroup,
            User teacher,
            ExamAttempt attempt,
            List<Question> questions,
            Map<Long, List<QuestionOption>> optionsByQ,
            Map<Long, AttemptAnswer> answerMap
    ) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Phuc_Khao_" + attempt.getStudentCode());
            sheet.setDisplayGridlines(true);

            CellStyle titleStyle = workbook.createCellStyle();
            XSSFFont titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 16);
            titleFont.setColor(IndexedColors.DARK_BLUE.getIndex());
            titleStyle.setFont(titleFont);
            titleStyle.setAlignment(HorizontalAlignment.CENTER);

            CellStyle boldHeaderStyle = workbook.createCellStyle();
            XSSFFont headerFont = workbook.createFont();
            headerFont.setBold(true);
            boldHeaderStyle.setFont(headerFont);
            boldHeaderStyle.setFillForegroundColor(IndexedColors.PALE_BLUE.getIndex());
            boldHeaderStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            boldHeaderStyle.setAlignment(HorizontalAlignment.CENTER);
            boldHeaderStyle.setBorderBottom(BorderStyle.THIN);
            boldHeaderStyle.setBorderTop(BorderStyle.THIN);
            boldHeaderStyle.setBorderLeft(BorderStyle.THIN);
            boldHeaderStyle.setBorderRight(BorderStyle.THIN);

            CellStyle cellStyle = workbook.createCellStyle();
            cellStyle.setBorderBottom(BorderStyle.THIN);
            cellStyle.setBorderTop(BorderStyle.THIN);
            cellStyle.setBorderLeft(BorderStyle.THIN);
            cellStyle.setBorderRight(BorderStyle.THIN);
            cellStyle.setWrapText(true);

            Row r0 = sheet.createRow(0);
            Cell c0 = r0.createCell(0);
            c0.setCellValue("PHIẾU BÀI LÀM CHI TIẾT THÍ SINH (PHÚC KHẢO)");
            c0.setCellStyle(titleStyle);
            sheet.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, 6));

            int rowIdx = 2;
            Row m1 = sheet.createRow(rowIdx++);
            m1.createCell(0).setCellValue("Họ và tên: " + attempt.getFullName());
            m1.createCell(3).setCellValue("MSSV: " + attempt.getStudentCode());

            Row m2 = sheet.createRow(rowIdx++);
            m2.createCell(0).setCellValue("Bài thi: " + exam.getTitle());
            m2.createCell(3).setCellValue("Mã biên nhận: " + (attempt.getLookupCode() != null ? attempt.getLookupCode() : "—"));

            Row m3 = sheet.createRow(rowIdx++);
            m3.createCell(0).setCellValue("Điểm TN: " + (attempt.getMcqScore() != null ? attempt.getMcqScore() : "—"));
            m3.createCell(3).setCellValue("Điểm TL: " + (attempt.getEssayScore() != null ? attempt.getEssayScore() : "—"));

            Row m4 = sheet.createRow(rowIdx++);
            m4.createCell(0).setCellValue("TỔNG ĐIỂM: " + (attempt.getTotalScore() != null ? attempt.getTotalScore() : "—") + " / " + exam.getMaxScore());
            m4.createCell(3).setCellValue("Trạng thái: " + attempt.getGradingStatus());

            rowIdx++;

            Row hRow = sheet.createRow(rowIdx++);
            String[] headers = {"Câu", "Loại", "Nội dung câu hỏi", "Bài làm của thí sinh", "Đáp án đúng / Hướng dẫn chấm", "Điểm đạt", "Nhận xét của GV"};
            for (int i = 0; i < headers.length; i++) {
                Cell ch = hRow.createCell(i);
                ch.setCellValue(headers[i]);
                ch.setCellStyle(boldHeaderStyle);
            }

            int qNum = 1;
            for (Question q : questions) {
                Row row = sheet.createRow(rowIdx++);
                AttemptAnswer ans = answerMap.get(q.getId());

                row.createCell(0).setCellValue("Câu " + (qNum++));
                row.getCell(0).setCellStyle(cellStyle);

                row.createCell(1).setCellValue(q.getKind());
                row.getCell(1).setCellStyle(cellStyle);

                row.createCell(2).setCellValue(q.getContent());
                row.getCell(2).setCellStyle(cellStyle);

                // Student response
                String studentAns = "—";
                String correctAns = "—";

                if ("ESSAY".equalsIgnoreCase(q.getKind())) {
                    studentAns = (ans != null && ans.getEssayText() != null) ? ans.getEssayText() : "(Chưa trả lời)";
                    correctAns = q.getReferenceAnswer() != null ? q.getReferenceAnswer() : "(Không có hướng dẫn)";
                } else {
                    List<QuestionOption> opts = optionsByQ.getOrDefault(q.getId(), Collections.emptyList());
                    Set<Long> selectedIds = (ans != null && ans.getSelectedOptionIds() != null && !ans.getSelectedOptionIds().isBlank())
                            ? Arrays.stream(ans.getSelectedOptionIds().split(",")).map(String::trim).map(Long::parseLong).collect(Collectors.toSet())
                            : Collections.emptySet();

                    studentAns = opts.stream().filter(o -> selectedIds.contains(o.getId())).map(QuestionOption::getContent).collect(Collectors.joining("; "));
                    if (studentAns.isEmpty()) studentAns = "(Chưa chọn)";

                    correctAns = opts.stream().filter(o -> Boolean.TRUE.equals(o.getIsCorrect())).map(QuestionOption::getContent).collect(Collectors.joining("; "));
                }

                row.createCell(3).setCellValue(studentAns);
                row.getCell(3).setCellStyle(cellStyle);

                row.createCell(4).setCellValue(correctAns);
                row.getCell(4).setCellStyle(cellStyle);

                row.createCell(5).setCellValue(ans != null && ans.getScore() != null ? ans.getScore().toString() : "0.00");
                row.getCell(5).setCellStyle(cellStyle);

                row.createCell(6).setCellValue(ans != null && ans.getTeacherComment() != null ? ans.getTeacherComment() : "");
                row.getCell(6).setCellStyle(cellStyle);
            }

            sheet.setColumnWidth(0, 10 * 256);
            sheet.setColumnWidth(1, 10 * 256);
            sheet.setColumnWidth(2, 35 * 256);
            sheet.setColumnWidth(3, 30 * 256);
            sheet.setColumnWidth(4, 30 * 256);
            sheet.setColumnWidth(5, 12 * 256);
            sheet.setColumnWidth(6, 25 * 256);

            workbook.write(bos);
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi xuất phiếu bài làm XLSX: ", e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file XLSX: " + e.getMessage());
        }
    }

    private byte[] exportR4Docx(
            Exam exam,
            CourseSection cs,
            Subject subject,
            ClassGroup classGroup,
            User teacher,
            ExamAttempt attempt,
            List<Question> questions,
            Map<Long, List<QuestionOption>> optionsByQ,
            Map<Long, AttemptAnswer> answerMap
    ) {
        try (XWPFDocument doc = new XWPFDocument();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {

            XWPFParagraph pTitle = doc.createParagraph();
            pTitle.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun rTitle = pTitle.createRun();
            rTitle.setText("PHIẾU BÀI LÀM CHI TIẾT THÍ SINH");
            rTitle.setFontSize(16);
            rTitle.setBold(true);

            XWPFParagraph pInfo = doc.createParagraph();
            XWPFRun rInfo = pInfo.createRun();
            rInfo.setText("Họ tên: " + attempt.getFullName() + "\t\tMSSV: " + attempt.getStudentCode());
            rInfo.addBreak();
            rInfo.setText("Bài thi: " + exam.getTitle() + "\t\tMã biên nhận: " + (attempt.getLookupCode() != null ? attempt.getLookupCode() : "—"));
            rInfo.addBreak();
            rInfo.setText("Tổng điểm: " + (attempt.getTotalScore() != null ? attempt.getTotalScore() : "—") + " / " + exam.getMaxScore());
            rInfo.setFontSize(11);

            int qNum = 1;
            for (Question q : questions) {
                AttemptAnswer ans = answerMap.get(q.getId());

                XWPFParagraph pQ = doc.createParagraph();
                pQ.setSpacingBefore(100);
                XWPFRun rQ = pQ.createRun();
                rQ.setText("Câu " + (qNum++) + " [" + q.getKind() + "] (" + q.getPoints() + " điểm): " + q.getContent());
                rQ.setBold(true);

                if ("ESSAY".equalsIgnoreCase(q.getKind())) {
                    XWPFParagraph pAns = doc.createParagraph();
                    XWPFRun rAns = pAns.createRun();
                    rAns.setText("Bài làm của thí sinh: ");
                    rAns.setItalic(true);
                    rAns.addBreak();
                    rAns.setText(ans != null && ans.getEssayText() != null ? ans.getEssayText() : "(Chưa trả lời)");
                    rAns.addBreak();
                    rAns.setText("Điểm chấm: " + (ans != null && ans.getScore() != null ? ans.getScore() : "0.00"));
                    if (ans != null && ans.getTeacherComment() != null) {
                        rAns.addBreak();
                        rAns.setText("Nhận xét: " + ans.getTeacherComment());
                    }
                } else {
                    List<QuestionOption> opts = optionsByQ.getOrDefault(q.getId(), Collections.emptyList());
                    Set<Long> selectedIds = (ans != null && ans.getSelectedOptionIds() != null && !ans.getSelectedOptionIds().isBlank())
                            ? Arrays.stream(ans.getSelectedOptionIds().split(",")).map(String::trim).map(Long::parseLong).collect(Collectors.toSet())
                            : Collections.emptySet();

                    for (QuestionOption o : opts) {
                        XWPFParagraph pOpt = doc.createParagraph();
                        pOpt.setIndentationLeft(300);
                        XWPFRun rOpt = pOpt.createRun();
                        boolean chosen = selectedIds.contains(o.getId());
                        boolean correct = Boolean.TRUE.equals(o.getIsCorrect());
                        String mark = (chosen ? "[X] " : "[ ] ") + o.getContent() + (correct ? "  (ĐÁP ÁN ĐÚNG)" : "");
                        rOpt.setText(mark);
                        if (correct) rOpt.setBold(true);
                    }
                }
            }

            doc.write(bos);
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi xuất phiếu bài làm DOCX: ", e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file DOCX: " + e.getMessage());
        }
    }

    private byte[] exportR4Pdf(
            Exam exam,
            CourseSection cs,
            Subject subject,
            ClassGroup classGroup,
            User teacher,
            ExamAttempt attempt,
            List<Question> questions,
            Map<Long, List<QuestionOption>> optionsByQ,
            Map<Long, AttemptAnswer> answerMap
    ) {
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 25, 25, 25, 25);
            PdfWriter.getInstance(document, bos);
            document.open();

            Font fontTitle = pdfFontService.getBold(15);
            Font fontHeader = pdfFontService.getBold(10);
            Font fontCell = pdfFontService.getRegular(10);
            Font fontBold = pdfFontService.getBold(10);
            Font fontItalic = pdfFontService.getItalic(10);

            Paragraph pTitle = new Paragraph("PHIẾU BÀI LÀM CHI TIẾT THÍ SINH", fontTitle);
            pTitle.setAlignment(Element.ALIGN_CENTER);
            pTitle.setSpacingAfter(10);
            document.add(pTitle);

            PdfPTable infoTable = new PdfPTable(2);
            infoTable.setWidthPercentage(100);
            infoTable.setSpacingAfter(12);

            addInfoCell(infoTable, "Họ và tên: " + attempt.getFullName(), fontBold);
            addInfoCell(infoTable, "MSSV: " + attempt.getStudentCode(), fontBold);
            addInfoCell(infoTable, "Bài thi: " + exam.getTitle(), fontCell);
            addInfoCell(infoTable, "Mã biên nhận: " + (attempt.getLookupCode() != null ? attempt.getLookupCode() : "—"), fontCell);
            addInfoCell(infoTable, "Điểm TN: " + (attempt.getMcqScore() != null ? attempt.getMcqScore() : "—"), fontCell);
            addInfoCell(infoTable, "Điểm TL: " + (attempt.getEssayScore() != null ? attempt.getEssayScore() : "—"), fontCell);
            addInfoCell(infoTable, "TỔNG ĐIỂM: " + (attempt.getTotalScore() != null ? attempt.getTotalScore() : "—") + " / " + exam.getMaxScore(), fontBold);
            addInfoCell(infoTable, "Trạng thái: " + attempt.getGradingStatus(), fontCell);
            document.add(infoTable);

            int qNum = 1;
            for (Question q : questions) {
                AttemptAnswer ans = answerMap.get(q.getId());

                Paragraph pQ = new Paragraph("Câu " + (qNum++) + " [" + q.getKind() + "] (" + q.getPoints() + " điểm): " + q.getContent(), fontBold);
                pQ.setSpacingBefore(8);
                document.add(pQ);

                if ("ESSAY".equalsIgnoreCase(q.getKind())) {
                    Paragraph pAns = new Paragraph("Bài làm của thí sinh: " + (ans != null && ans.getEssayText() != null ? ans.getEssayText() : "(Chưa trả lời)"), fontCell);
                    pAns.setIndentationLeft(15);
                    document.add(pAns);

                    Paragraph pGrade = new Paragraph("Điểm chấm: " + (ans != null && ans.getScore() != null ? ans.getScore() : "0.00") +
                            (ans != null && ans.getTeacherComment() != null ? " | Nhận xét: " + ans.getTeacherComment() : ""), fontItalic);
                    pGrade.setIndentationLeft(15);
                    document.add(pGrade);
                } else {
                    List<QuestionOption> opts = optionsByQ.getOrDefault(q.getId(), Collections.emptyList());
                    Set<Long> selectedIds = (ans != null && ans.getSelectedOptionIds() != null && !ans.getSelectedOptionIds().isBlank())
                            ? Arrays.stream(ans.getSelectedOptionIds().split(",")).map(String::trim).map(Long::parseLong).collect(Collectors.toSet())
                            : Collections.emptySet();

                    for (QuestionOption o : opts) {
                        boolean chosen = selectedIds.contains(o.getId());
                        boolean correct = Boolean.TRUE.equals(o.getIsCorrect());
                        String mark = (chosen ? "☑ " : "☐ ") + o.getContent() + (correct ? "  ✓ [Đáp án đúng]" : "");
                        Paragraph pOpt = new Paragraph(mark, correct ? fontBold : fontCell);
                        pOpt.setIndentationLeft(15);
                        document.add(pOpt);
                    }
                }
            }

            document.close();
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi khi xuất phiếu bài làm PDF: ", e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file PDF: " + e.getMessage());
        }
    }

    private void addInfoCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPadding(3);
        table.addCell(cell);
    }
}
