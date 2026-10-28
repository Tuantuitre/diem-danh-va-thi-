package com.qrattend.join;

import com.qrattend.attendance.AttendanceSession;
import com.qrattend.attendance.AttendanceSessionRepository;
import com.qrattend.catalog.*;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.config.AppProperties;
import com.qrattend.device.ClientIpResolver;
import com.qrattend.exam.Exam;
import com.qrattend.exam.ExamRepository;
import com.qrattend.ratelimit.RateLimitService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

/**
 * R2.1 — Endpoint công khai giải mã mã 6 chữ số thành phiên điểm danh hoặc bài thi đang mở.
 */
@RestController
@RequestMapping("/api/v1/public/join")
@RequiredArgsConstructor
public class PublicJoinController {

    private final JoinCodeService joinCodeService;
    private final AttendanceSessionRepository attendanceSessionRepository;
    private final ExamRepository examRepository;
    private final CourseSectionRepository courseSectionRepository;
    private final SubjectRepository subjectRepository;
    private final ClassGroupRepository classGroupRepository;
    private final RotatingQrService rotatingQrService;
    private final RateLimitService rateLimitService;
    private final ClientIpResolver clientIpResolver;
    private final AppProperties appProperties;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ResolveJoinCodeRequest {
        @NotBlank(message = "Vui lòng nhập mã 6 chữ số")
        private String code;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ResolveJoinCodeResponse {
        private String kind; // ATTENDANCE | EXAM
        private String token;
        private String title;
        private String subject;
        private String className;
        private String roomLabel;
        private String status;
        private String checkInTicket;
    }

    @PostMapping("/resolve")
    public ResponseEntity<ResolveJoinCodeResponse> resolve(
            @Valid @RequestBody ResolveJoinCodeRequest request,
            HttpServletRequest httpRequest
    ) {
        if (!appProperties.isJoinByCodeEnabled()) {
            throw new AppException(ErrorCode.JOIN_CODE_INVALID);
        }

        String clientIp = clientIpResolver.resolve(httpRequest);
        String cleanCode = request.getCode() != null ? request.getCode().trim() : "";

        rateLimitService.checkResolveAllowed(clientIp, cleanCode);

        if (!cleanCode.matches("^\\d{6}$")) {
            rateLimitService.recordFailure(clientIp, cleanCode);
            throw new AppException(ErrorCode.JOIN_CODE_INVALID);
        }

        // 1. Check active_join_code first
        Optional<ActiveJoinCode> activeOpt = joinCodeService.findActiveByCode(cleanCode);
        if (activeOpt.isPresent()) {
            ActiveJoinCode active = activeOpt.get();
            if (JoinCodeService.KIND_ATTENDANCE.equals(active.getKind())) {
                Optional<AttendanceSession> sOpt = attendanceSessionRepository.findByIdAndDeletedAtIsNull(active.getRefId());
                if (sOpt.isPresent() && "OPEN".equals(sOpt.get().getStatus()) && Boolean.TRUE.equals(sOpt.get().getAllowManualCode())) {
                    rateLimitService.recordSuccess(clientIp);
                    return ResponseEntity.ok(buildAttendanceResolve(sOpt.get()));
                }
            } else if (JoinCodeService.KIND_EXAM.equals(active.getKind())) {
                Optional<Exam> eOpt = examRepository.findByIdAndDeletedAtIsNull(active.getRefId());
                if (eOpt.isPresent()
                        && ("PUBLISHED".equals(eOpt.get().getStatus()) || "RUNNING".equals(eOpt.get().getStatus()))
                        && Boolean.TRUE.equals(eOpt.get().getAllowManualCode())) {
                    rateLimitService.recordSuccess(clientIp);
                    return ResponseEntity.ok(buildExamResolve(eOpt.get()));
                }
            }
        }

        // 2. Fallback lookup directly on attendance_session / exam (for pre-seeded or legacy rows)
        Optional<AttendanceSession> sessionOpt = attendanceSessionRepository
                .findByJoinCodeAndStatusAndDeletedAtIsNull(cleanCode, "OPEN");
        if (sessionOpt.isPresent() && Boolean.TRUE.equals(sessionOpt.get().getAllowManualCode())) {
            rateLimitService.recordSuccess(clientIp);
            return ResponseEntity.ok(buildAttendanceResolve(sessionOpt.get()));
        }

        Optional<Exam> examOpt = examRepository.findByJoinCodeAndDeletedAtIsNull(cleanCode);
        if (examOpt.isPresent()) {
            Exam exam = examOpt.get();
            if (("PUBLISHED".equals(exam.getStatus()) || "RUNNING".equals(exam.getStatus()))
                    && Boolean.TRUE.equals(exam.getAllowManualCode())) {
                rateLimitService.recordSuccess(clientIp);
                return ResponseEntity.ok(buildExamResolve(exam));
            }
        }

        rateLimitService.recordFailure(clientIp, cleanCode);
        throw new AppException(ErrorCode.JOIN_CODE_INVALID);
    }

    private ResolveJoinCodeResponse buildAttendanceResolve(AttendanceSession session) {
        CourseSection cs = courseSectionRepository.findById(session.getCourseSectionId()).orElse(null);
        Subject subject = (cs != null && cs.getSubjectId() != null)
                ? subjectRepository.findById(cs.getSubjectId()).orElse(null) : null;
        ClassGroup cg = (cs != null && cs.getClassId() != null)
                ? classGroupRepository.findById(cs.getClassId()).orElse(null) : null;

        String secret = session.getQrSecret() != null ? session.getQrSecret() : session.getQrToken();
        String ticket = rotatingQrService.issueCheckInTicket(session.getId(), secret);

        return ResolveJoinCodeResponse.builder()
                .kind(JoinCodeService.KIND_ATTENDANCE)
                .token(session.getQrToken())
                .title(session.getTitle())
                .subject(subject != null ? subject.getName() : "Môn học")
                .className(cg != null ? cg.getName() : "Lớp")
                .roomLabel(session.getRoomLabel())
                .status(session.getStatus())
                .checkInTicket(ticket)
                .build();
    }

    private ResolveJoinCodeResponse buildExamResolve(Exam exam) {
        CourseSection cs = courseSectionRepository.findById(exam.getCourseSectionId()).orElse(null);
        Subject subject = (cs != null && cs.getSubjectId() != null)
                ? subjectRepository.findById(cs.getSubjectId()).orElse(null) : null;
        ClassGroup cg = (cs != null && cs.getClassId() != null)
                ? classGroupRepository.findById(cs.getClassId()).orElse(null) : null;

        return ResolveJoinCodeResponse.builder()
                .kind(JoinCodeService.KIND_EXAM)
                .token(exam.getJoinToken())
                .title(exam.getTitle())
                .subject(subject != null ? subject.getName() : "Môn học")
                .className(cg != null ? cg.getName() : "Lớp")
                .roomLabel(exam.getRoomLabel())
                .status(exam.getStatus())
                .build();
    }
}
