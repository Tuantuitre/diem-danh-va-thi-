package com.qrattend.report;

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
import com.qrattend.attempt.ExamAttempt;
import com.qrattend.attempt.ExamAttemptRepository;
import com.qrattend.attendance.AttendanceScoreService;
import com.qrattend.attendance.dto.PublicAttendanceDtos.AttendanceSummaryResponse;
import com.qrattend.attendance.dto.PublicAttendanceDtos.StudentAttendanceSummaryDto;
import com.qrattend.catalog.*;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.exam.Exam;
import com.qrattend.exam.ExamRepository;
import com.qrattend.export.ExportFormat;
import com.qrattend.export.ExportUtil;
import com.qrattend.export.PdfFontService;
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
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportService {

    private final CourseSectionRepository courseSectionRepository;
    private final AttendanceScoreService attendanceScoreService;
    private final ExamRepository examRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final SubjectRepository subjectRepository;
    private final ClassGroupRepository classGroupRepository;
    private final FacultyRepository facultyRepository;
    private final UserRepository userRepository;
    private final PdfFontService pdfFontService;

    public record ExportResult(byte[] bytes, String fileName, ExportFormat format) {}

    @Transactional(readOnly = true)
    public ReportDto.AttendanceBanSummary getAttendanceSummary(Long courseSectionId, Long teacherId) {
        CourseSection cs = getAndVerifyCourseSection(courseSectionId, teacherId);
        Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
        ClassGroup classGroup = classGroupRepository.findById(cs.getClassId()).orElse(null);

        AttendanceSummaryResponse summary = attendanceScoreService.calculateSummary(cs);

        int totalSessions = summary.getTotalSessions() != null ? summary.getTotalSessions() : 15;
        int maxAllowed = summary.getMaxAbsentPercent() != null ? (totalSessions * summary.getMaxAbsentPercent().intValue() / 100) : 3;

        List<ReportDto.StudentAttendanceItem> studentItems = summary.getStudents() != null
                ? summary.getStudents().stream()
                .map(s -> new ReportDto.StudentAttendanceItem(
                        s.getStudentId(),
                        s.getStudentCode(),
                        s.getFullName(),
                        totalSessions,
                        s.getPresentCount(),
                        s.getLateCount(),
                        s.getExcusedCount(),
                        s.getUnexcusedCount(),
                        s.getAttendanceScore(),
                        s.isExamBanned(),
                        s.getBanOverrideReason()
                ))
                .toList()
                : Collections.emptyList();

        int eligibleCount = (int) studentItems.stream().filter(s -> !s.banned()).count();
        int bannedCount = (int) studentItems.stream().filter(ReportDto.StudentAttendanceItem::banned).count();

        return new ReportDto.AttendanceBanSummary(
                cs.getId(),
                subject != null ? subject.getCode() : "",
                subject != null ? subject.getName() : "",
                classGroup != null ? classGroup.getCode() : "",
                classGroup != null ? classGroup.getName() : "",
                cs.getTerm(),
                totalSessions,
                maxAllowed,
                studentItems.size(),
                eligibleCount,
                bannedCount,
                studentItems
        );
    }

    @Transactional(readOnly = true)
    public ReportDto.ExamGradeSummary getExamResults(Long courseSectionId, Long examId, Long teacherId) {
        CourseSection cs = getAndVerifyCourseSection(courseSectionId, teacherId);

        List<Exam> exams = examRepository.findByCourseSectionId(courseSectionId);
        if (exams.isEmpty()) {
            return new ReportDto.ExamGradeSummary(
                    courseSectionId, null, "Chưa có bài thi", "MCQ", 0,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    new ReportDto.GradeDistribution(0, 0, 0, 0, 0),
                    Collections.emptyList()
            );
        }

        Exam exam = null;
        if (examId != null) {
            exam = exams.stream().filter(e -> e.getId().equals(examId)).findFirst().orElse(null);
        }
        if (exam == null) {
            exam = exams.get(0);
        }

        List<ExamAttempt> attempts = examAttemptRepository.findByExamId(exam.getId());

        int excellent = 0;
        int good = 0;
        int average = 0;
        int weak = 0;
        int poor = 0;

        BigDecimal sum = BigDecimal.ZERO;
        BigDecimal max = BigDecimal.ZERO;
        BigDecimal min = attempts.isEmpty() ? BigDecimal.ZERO : BigDecimal.valueOf(10);
        int gradedCount = 0;

        List<ReportDto.StudentGradeItem> studentGradeItems = new ArrayList<>();

        for (ExamAttempt a : attempts) {
            BigDecimal score = com.qrattend.common.ScoreResolver.resolveDisplayScore(a);
            String classification = classifyGrade(score);

            if (score != null) {
                if (score.compareTo(BigDecimal.valueOf(8.5)) >= 0) excellent++;
                else if (score.compareTo(BigDecimal.valueOf(7.0)) >= 0) good++;
                else if (score.compareTo(BigDecimal.valueOf(5.5)) >= 0) average++;
                else if (score.compareTo(BigDecimal.valueOf(4.0)) >= 0) weak++;
                else poor++;

                sum = sum.add(score);
                if (score.compareTo(max) > 0) max = score;
                if (score.compareTo(min) < 0) min = score;
                gradedCount++;
            }

            studentGradeItems.add(new ReportDto.StudentGradeItem(
                    a.getStudentCode(),
                    a.getFullName(),
                    score,
                    a.getStatus(),
                    classification
            ));
        }

        BigDecimal avg = gradedCount > 0
                ? sum.divide(BigDecimal.valueOf(gradedCount), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        BigDecimal reportedMin = gradedCount > 0 ? min : BigDecimal.ZERO;

        return new ReportDto.ExamGradeSummary(
                courseSectionId,
                exam.getId(),
                exam.getTitle(),
                exam.getType(),
                attempts.size(),
                avg,
                max,
                reportedMin,
                new ReportDto.GradeDistribution(excellent, good, average, weak, poor),
                studentGradeItems
        );
    }

    @Transactional(readOnly = true)
    public ReportDto.ClassAverageSummary getClassAverage(Long courseSectionId, Long teacherId) {
        CourseSection cs = getAndVerifyCourseSection(courseSectionId, teacherId);
        Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
        ClassGroup classGroup = classGroupRepository.findById(cs.getClassId()).orElse(null);

        ReportDto.AttendanceBanSummary attSummary = getAttendanceSummary(courseSectionId, teacherId);
        ReportDto.ExamGradeSummary examSummary = getExamResults(courseSectionId, null, teacherId);

        BigDecimal avgAtt = BigDecimal.ZERO;
        if (!attSummary.students().isEmpty()) {
            BigDecimal sumAtt = attSummary.students().stream()
                    .map(ReportDto.StudentAttendanceItem::attendanceScore)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            avgAtt = sumAtt.divide(BigDecimal.valueOf(attSummary.students().size()), 2, RoundingMode.HALF_UP);
        }

        BigDecimal avgExam = examSummary.averageScore();
        BigDecimal overall = avgAtt.add(avgExam).divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);

        return new ReportDto.ClassAverageSummary(
                cs.getId(),
                subject != null ? subject.getName() : "",
                classGroup != null ? classGroup.getName() : "",
                attSummary.totalStudents(),
                avgAtt,
                avgExam,
                overall
        );
    }

    // =========================================================================
    // EXPORT R5: BAN LIST & ELIGIBILITY
    // =========================================================================
    @Transactional(readOnly = true)
    public ExportResult exportBanList(Long courseSectionId, ExportFormat format, Long teacherId) {
        CourseSection cs = getAndVerifyCourseSection(courseSectionId, teacherId);
        Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
        ClassGroup classGroup = classGroupRepository.findById(cs.getClassId()).orElse(null);
        ReportDto.AttendanceBanSummary summary = getAttendanceSummary(courseSectionId, teacherId);

        String safeSubject = ExportUtil.toSafeFileName(subject != null ? subject.getName() : "MonHoc");
        String safeClass = ExportUtil.toSafeFileName(classGroup != null ? classGroup.getCode() : "Lop");
        String fileName = "DanhSachCamThi_" + safeSubject + "_" + safeClass + "." + format.getExtension();

        byte[] bytes;
        switch (format) {
            case XLSX -> bytes = exportBanListXlsx(summary, cs, subject, classGroup);
            case DOCX -> bytes = exportBanListDocx(summary, cs, subject, classGroup);
            case PDF -> bytes = exportBanListPdf(summary, cs, subject, classGroup);
            default -> bytes = exportBanListXlsx(summary, cs, subject, classGroup);
        }
        return new ExportResult(bytes, fileName, format);
    }

    // =========================================================================
    // EXPORT R6: GRADE DISTRIBUTION & AVERAGE
    // =========================================================================
    @Transactional(readOnly = true)
    public ExportResult exportGradeDistribution(Long courseSectionId, Long examId, ExportFormat format, Long teacherId) {
        CourseSection cs = getAndVerifyCourseSection(courseSectionId, teacherId);
        Subject subject = subjectRepository.findById(cs.getSubjectId()).orElse(null);
        ClassGroup classGroup = classGroupRepository.findById(cs.getClassId()).orElse(null);
        ReportDto.ExamGradeSummary gradeSummary = getExamResults(courseSectionId, examId, teacherId);

        String safeSubject = ExportUtil.toSafeFileName(subject != null ? subject.getName() : "MonHoc");
        String safeClass = ExportUtil.toSafeFileName(classGroup != null ? classGroup.getCode() : "Lop");
        String fileName = "PhoDiemThi_" + safeSubject + "_" + safeClass + "." + format.getExtension();

        byte[] bytes;
        switch (format) {
            case XLSX -> bytes = exportGradeDistributionXlsx(gradeSummary, cs, subject, classGroup);
            case DOCX -> bytes = exportGradeDistributionDocx(gradeSummary, cs, subject, classGroup);
            case PDF -> bytes = exportGradeDistributionPdf(gradeSummary, cs, subject, classGroup);
            default -> bytes = exportGradeDistributionXlsx(gradeSummary, cs, subject, classGroup);
        }
        return new ExportResult(bytes, fileName, format);
    }

    private CourseSection getAndVerifyCourseSection(Long courseSectionId, Long teacherId) {
        CourseSection cs = courseSectionRepository.findById(courseSectionId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần"));
        if (teacherId != null && !cs.getTeacherId().equals(teacherId)) {
            // Check if teacher or admin/manager
            User user = userRepository.findById(teacherId).orElse(null);
            if (user != null && !"ADMIN".equals(user.getRole()) && !"MANAGER".equals(user.getRole())) {
                throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền truy cập lớp học phần này");
            }
        }
        return cs;
    }

    private String classifyGrade(BigDecimal score) {
        if (score == null) return "Chưa có";
        if (score.compareTo(BigDecimal.valueOf(8.5)) >= 0) return "Giỏi";
        if (score.compareTo(BigDecimal.valueOf(7.0)) >= 0) return "Khá";
        if (score.compareTo(BigDecimal.valueOf(5.5)) >= 0) return "Trung bình";
        if (score.compareTo(BigDecimal.valueOf(4.0)) >= 0) return "Yếu";
        return "Kém";
    }

    // --- R5 XLSX ---
    private byte[] exportBanListXlsx(ReportDto.AttendanceBanSummary summary, CourseSection cs, Subject subject, ClassGroup classGroup) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("DanhSachCamThi");
            sheet.setDisplayGridlines(true);

            CellStyle titleStyle = workbook.createCellStyle();
            XSSFFont titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            titleStyle.setFont(titleFont);

            Row r0 = sheet.createRow(0);
            Cell c0 = r0.createCell(0);
            c0.setCellValue("DANH SÁCH SINH VIÊN ĐỦ ĐIỀU KIỆN VÀ BỊ CẤM THI");
            c0.setCellStyle(titleStyle);

            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("Môn: " + (subject != null ? subject.getName() : "") + " | Lớp: " + (classGroup != null ? classGroup.getName() : "") + " | Học kỳ: " + cs.getTerm());

            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue("Tổng SV: " + summary.totalStudents() + " | Đủ điều kiện: " + summary.eligibleCount() + " | Bị cấm thi: " + summary.bannedCount());

            // Header table
            CellStyle hStyle = workbook.createCellStyle();
            XSSFFont hFont = workbook.createFont();
            hFont.setBold(true);
            hFont.setColor(IndexedColors.WHITE.getIndex());
            hStyle.setFont(hFont);
            hStyle.setFillForegroundColor(IndexedColors.ROYAL_BLUE.getIndex());
            hStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            hStyle.setAlignment(HorizontalAlignment.CENTER);

            Row header = sheet.createRow(4);
            String[] headers = {"STT", "MSSV", "Họ và tên", "Tổng buổi", "Vắng KP", "Vắng CP", "Điểm CC", "Trạng thái thi", "Lý do cấm"};
            for (int i = 0; i < headers.length; i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(hStyle);
            }

            int rowIdx = 5;
            int stt = 1;
            for (ReportDto.StudentAttendanceItem s : summary.students()) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(stt++);
                row.createCell(1).setCellValue(s.studentCode());
                row.createCell(2).setCellValue(s.fullName());
                row.createCell(3).setCellValue(s.totalSessions());
                row.createCell(4).setCellValue(s.unexcusedCount());
                row.createCell(5).setCellValue(s.excusedCount());
                row.createCell(6).setCellValue(s.attendanceScore() != null ? s.attendanceScore().doubleValue() : 0.0);
                row.createCell(7).setCellValue(s.banned() ? "CẤM THI" : "ĐỦ ĐIỀU KIỆN");
                row.createCell(8).setCellValue(s.banReason() != null ? s.banReason() : "");
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(bos);
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Failed to export Ban List XLSX: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file Excel");
        }
    }

    // --- R5 DOCX ---
    private byte[] exportBanListDocx(ReportDto.AttendanceBanSummary summary, CourseSection cs, Subject subject, ClassGroup classGroup) {
        try (XWPFDocument doc = new XWPFDocument();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {

            XWPFParagraph titlePara = doc.createParagraph();
            titlePara.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun titleRun = titlePara.createRun();
            titleRun.setText("DANH SÁCH SINH VIÊN BỊ CẤM THI / ĐỦ ĐIỀU KIỆN DỰ THI");
            titleRun.setBold(true);
            titleRun.setFontSize(14);

            XWPFParagraph subPara = doc.createParagraph();
            XWPFRun subRun = subPara.createRun();
            subRun.setText("Môn học: " + (subject != null ? subject.getName() : "") + " — Lớp: " + (classGroup != null ? classGroup.getName() : ""));
            subRun.addBreak();
            subRun.setText("Tổng số SV: " + summary.totalStudents() + " | Đủ ĐK dự thi: " + summary.eligibleCount() + " | Bị cấm thi: " + summary.bannedCount());

            XWPFTable table = doc.createTable();
            XWPFTableRow header = table.getRow(0);
            header.getCell(0).setText("STT");
            header.addNewTableCell().setText("MSSV");
            header.addNewTableCell().setText("Họ và tên");
            header.addNewTableCell().setText("Vắng KP");
            header.addNewTableCell().setText("Điểm CC");
            header.addNewTableCell().setText("Trạng thái");
            header.addNewTableCell().setText("Lý do cấm");

            int stt = 1;
            for (ReportDto.StudentAttendanceItem s : summary.students()) {
                XWPFTableRow row = table.createRow();
                row.getCell(0).setText(String.valueOf(stt++));
                row.getCell(1).setText(s.studentCode());
                row.getCell(2).setText(s.fullName());
                row.getCell(3).setText(String.valueOf(s.unexcusedCount()));
                row.getCell(4).setText(s.attendanceScore() != null ? s.attendanceScore().toString() : "0");
                row.getCell(5).setText(s.banned() ? "CẤM THI" : "ĐỦ ĐIỀU KIỆN");
                row.getCell(6).setText(s.banReason() != null ? s.banReason() : "");
            }

            doc.write(bos);
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Failed to export Ban List DOCX: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file Word");
        }
    }

    // --- R5 PDF ---
    private byte[] exportBanListPdf(ReportDto.AttendanceBanSummary summary, CourseSection cs, Subject subject, ClassGroup classGroup) {
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 20, 20, 20, 20);
            PdfWriter.getInstance(doc, bos);
            doc.open();

            Font titleFont = pdfFontService.getBold(14);
            Font regular = pdfFontService.getRegular(10);
            Font bold = pdfFontService.getBold(10);

            Paragraph title = new Paragraph("DANH SÁCH SINH VIÊN ĐỦ ĐIỀU KIỆN VÀ BỊ CẤM THI", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            doc.add(title);

            Paragraph sub = new Paragraph("Môn học: " + (subject != null ? subject.getName() : "") + " | Lớp: " + (classGroup != null ? classGroup.getName() : "") + "\nTổng SV: " + summary.totalStudents() + " | Đủ ĐK dự thi: " + summary.eligibleCount() + " | Bị cấm thi: " + summary.bannedCount() + "\n\n", regular);
            doc.add(sub);

            PdfPTable table = new PdfPTable(7);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{1f, 2f, 3.5f, 1.2f, 1.5f, 2f, 3.5f});

            String[] headers = {"STT", "MSSV", "Họ và tên", "Vắng KP", "Điểm CC", "Trạng thái", "Lý do"};
            for (String h : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(h, bold));
                cell.setBackgroundColor(new Color(230, 235, 245));
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                cell.setPadding(5);
                table.addCell(cell);
            }

            int stt = 1;
            for (ReportDto.StudentAttendanceItem s : summary.students()) {
                table.addCell(new Phrase(String.valueOf(stt++), regular));
                table.addCell(new Phrase(s.studentCode(), regular));
                table.addCell(new Phrase(s.fullName(), regular));
                table.addCell(new Phrase(String.valueOf(s.unexcusedCount()), regular));
                table.addCell(new Phrase(s.attendanceScore() != null ? s.attendanceScore().toString() : "0", regular));
                
                PdfPCell statusCell = new PdfPCell(new Phrase(s.banned() ? "CẤM THI" : "ĐỦ ĐK", bold));
                if (s.banned()) {
                    statusCell.setBackgroundColor(new Color(254, 226, 226));
                }
                table.addCell(statusCell);
                table.addCell(new Phrase(s.banReason() != null ? s.banReason() : "", regular));
            }

            doc.add(table);
            doc.close();
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Failed to export Ban List PDF: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file PDF");
        }
    }

    // --- R6 XLSX ---
    private byte[] exportGradeDistributionXlsx(ReportDto.ExamGradeSummary gradeSummary, CourseSection cs, Subject subject, ClassGroup classGroup) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("PhoDiemThi");
            sheet.setDisplayGridlines(true);

            CellStyle titleStyle = workbook.createCellStyle();
            XSSFFont titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            titleStyle.setFont(titleFont);

            Row r0 = sheet.createRow(0);
            Cell c0 = r0.createCell(0);
            c0.setCellValue("BÁO CÁO PHỔ ĐIỂM VÀ ĐIỂM TRUNG BÌNH LỚP");
            c0.setCellStyle(titleStyle);

            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("Môn học: " + (subject != null ? subject.getName() : "") + " | Lớp: " + (classGroup != null ? classGroup.getName() : "") + " | Bài thi: " + gradeSummary.examTitle());

            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue("Điểm trung bình: " + gradeSummary.averageScore() + " | Cao nhất: " + gradeSummary.maxScore() + " | Thấp nhất: " + gradeSummary.minScore());

            // Distribution Table
            Row distHeader = sheet.createRow(4);
            distHeader.createCell(0).setCellValue("Xếp loại");
            distHeader.createCell(1).setCellValue("Khoảng điểm");
            distHeader.createCell(2).setCellValue("Số lượng");

            Row d1 = sheet.createRow(5);
            d1.createCell(0).setCellValue("Giỏi"); d1.createCell(1).setCellValue("8.5 - 10.0"); d1.createCell(2).setCellValue(gradeSummary.distribution().excellentCount());
            Row d2 = sheet.createRow(6);
            d2.createCell(0).setCellValue("Khá"); d2.createCell(1).setCellValue("7.0 - 8.4"); d2.createCell(2).setCellValue(gradeSummary.distribution().goodCount());
            Row d3 = sheet.createRow(7);
            d3.createCell(0).setCellValue("Trung bình"); d3.createCell(1).setCellValue("5.5 - 6.9"); d3.createCell(2).setCellValue(gradeSummary.distribution().averageCount());
            Row d4 = sheet.createRow(8);
            d4.createCell(0).setCellValue("Yếu"); d4.createCell(1).setCellValue("4.0 - 5.4"); d4.createCell(2).setCellValue(gradeSummary.distribution().weakCount());
            Row d5 = sheet.createRow(9);
            d5.createCell(0).setCellValue("Kém"); d5.createCell(1).setCellValue("< 4.0"); d5.createCell(2).setCellValue(gradeSummary.distribution().poorCount());

            // Student list
            Row sHeader = sheet.createRow(11);
            sHeader.createCell(0).setCellValue("STT");
            sHeader.createCell(1).setCellValue("MSSV");
            sHeader.createCell(2).setCellValue("Họ và tên");
            sHeader.createCell(3).setCellValue("Điểm số");
            sHeader.createCell(4).setCellValue("Xếp loại");

            int rowIdx = 12;
            int stt = 1;
            for (ReportDto.StudentGradeItem s : gradeSummary.students()) {
                Row r = sheet.createRow(rowIdx++);
                r.createCell(0).setCellValue(stt++);
                r.createCell(1).setCellValue(s.studentCode());
                r.createCell(2).setCellValue(s.fullName());
                r.createCell(3).setCellValue(s.totalScore() != null ? s.totalScore().doubleValue() : 0.0);
                r.createCell(4).setCellValue(s.gradeClassification());
            }

            sheet.autoSizeColumn(0);
            sheet.autoSizeColumn(1);
            sheet.autoSizeColumn(2);
            sheet.autoSizeColumn(3);
            sheet.autoSizeColumn(4);

            workbook.write(bos);
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Failed to export Grade Distribution XLSX: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file Excel");
        }
    }

    // --- R6 DOCX ---
    private byte[] exportGradeDistributionDocx(ReportDto.ExamGradeSummary gradeSummary, CourseSection cs, Subject subject, ClassGroup classGroup) {
        try (XWPFDocument doc = new XWPFDocument();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {

            XWPFParagraph titlePara = doc.createParagraph();
            titlePara.setAlignment(ParagraphAlignment.CENTER);
            XWPFRun titleRun = titlePara.createRun();
            titleRun.setText("BÁO CÁO PHỔ ĐIỂM VÀ ĐIỂM TRUNG BÌNH");
            titleRun.setBold(true);
            titleRun.setFontSize(14);

            XWPFParagraph subPara = doc.createParagraph();
            XWPFRun subRun = subPara.createRun();
            subRun.setText("Môn: " + (subject != null ? subject.getName() : "") + " — Lớp: " + (classGroup != null ? classGroup.getName() : "") + " — Bài thi: " + gradeSummary.examTitle());
            subRun.addBreak();
            subRun.setText("Điểm TB lớp: " + gradeSummary.averageScore() + " | Điểm cao nhất: " + gradeSummary.maxScore() + " | Thấp nhất: " + gradeSummary.minScore());

            XWPFTable table = doc.createTable();
            XWPFTableRow header = table.getRow(0);
            header.getCell(0).setText("STT");
            header.addNewTableCell().setText("MSSV");
            header.addNewTableCell().setText("Họ và tên");
            header.addNewTableCell().setText("Điểm");
            header.addNewTableCell().setText("Xếp loại");

            int stt = 1;
            for (ReportDto.StudentGradeItem s : gradeSummary.students()) {
                XWPFTableRow row = table.createRow();
                row.getCell(0).setText(String.valueOf(stt++));
                row.getCell(1).setText(s.studentCode());
                row.getCell(2).setText(s.fullName());
                row.getCell(3).setText(s.totalScore() != null ? s.totalScore().toString() : "0");
                row.getCell(4).setText(s.gradeClassification());
            }

            doc.write(bos);
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Failed to export Grade Distribution DOCX: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file Word");
        }
    }

    // --- R6 PDF ---
    private byte[] exportGradeDistributionPdf(ReportDto.ExamGradeSummary gradeSummary, CourseSection cs, Subject subject, ClassGroup classGroup) {
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 25, 25, 25, 25);
            PdfWriter.getInstance(doc, bos);
            doc.open();

            Font titleFont = pdfFontService.getBold(14);
            Font regular = pdfFontService.getRegular(10);
            Font bold = pdfFontService.getBold(10);

            Paragraph title = new Paragraph("BÁO CÁO PHỔ ĐIỂM VÀ ĐIỂM TRUNG BÌNH", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            doc.add(title);

            Paragraph sub = new Paragraph("Môn học: " + (subject != null ? subject.getName() : "") + " | Lớp: " + (classGroup != null ? classGroup.getName() : "") + " | Bài thi: " + gradeSummary.examTitle() + "\nĐiểm trung bình lớp: " + gradeSummary.averageScore() + " | Cao nhất: " + gradeSummary.maxScore() + " | Thấp nhất: " + gradeSummary.minScore() + "\n\n", regular);
            doc.add(sub);

            PdfPTable table = new PdfPTable(5);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{1f, 2.5f, 4f, 1.5f, 2f});

            String[] headers = {"STT", "MSSV", "Họ và tên", "Điểm", "Xếp loại"};
            for (String h : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(h, bold));
                cell.setBackgroundColor(new Color(230, 235, 245));
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                cell.setPadding(5);
                table.addCell(cell);
            }

            int stt = 1;
            for (ReportDto.StudentGradeItem s : gradeSummary.students()) {
                table.addCell(new Phrase(String.valueOf(stt++), regular));
                table.addCell(new Phrase(s.studentCode(), regular));
                table.addCell(new Phrase(s.fullName(), regular));
                table.addCell(new Phrase(s.totalScore() != null ? s.totalScore().toString() : "0", regular));
                table.addCell(new Phrase(s.gradeClassification(), regular));
            }

            doc.add(table);
            doc.close();
            return bos.toByteArray();
        } catch (Exception e) {
            log.error("Failed to export Grade Distribution PDF: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Không thể xuất file PDF");
        }
    }
}
