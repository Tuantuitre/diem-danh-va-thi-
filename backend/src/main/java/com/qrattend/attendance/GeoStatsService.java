package com.qrattend.attendance;

import com.qrattend.attempt.ExamAttempt;
import com.qrattend.attempt.ExamAttemptRepository;
import com.qrattend.catalog.CourseSection;
import com.qrattend.catalog.CourseSectionRepository;
import com.qrattend.common.AppException;
import com.qrattend.common.ErrorCode;
import com.qrattend.exam.Exam;
import com.qrattend.exam.ExamRepository;
import lombok.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * R7.7 — Thống kê phân bố khoảng cách GPS và độ chính xác (P50, P90, Max)
 * kèm gợi ý thông minh điều chỉnh bán kính cho giảng viên.
 */
@Service
@RequiredArgsConstructor
public class GeoStatsService {

    private final AttendanceSessionRepository attendanceSessionRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final ExamRepository examRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final CourseSectionRepository courseSectionRepository;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class GeoBucketDto {
        private String label; // <= R | R..2R | > 2R | Thiếu GPS
        private int count;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class GeoStatsResponseDto {
        private int totalSamples;
        private int configuredRadiusM;
        private int configuredMaxAccuracyM;
        private Integer p50DistanceM;
        private Integer p90DistanceM;
        private Integer maxDistanceM;
        private Integer p50AccuracyM;
        private Integer p90AccuracyM;
        private int inRangeCount;
        private int nearRangeCount;
        private int outOfRangeCount;
        private int missingGpsCount;
        private Integer suggestedRadiusM;
        private String suggestionText;
        private List<GeoBucketDto> buckets;
    }

    @Transactional(readOnly = true)
    public GeoStatsResponseDto getSessionGeoStats(Long sessionId, Long teacherId) {
        AttendanceSession session = attendanceSessionRepository.findByIdAndDeletedAtIsNull(sessionId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy buổi điểm danh"));
        CourseSection cs = courseSectionRepository.findById(session.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần"));
        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Không có quyền xem thống kê GPS của buổi này");
        }

        List<AttendanceRecord> records = attendanceRecordRepository.findBySessionIdOrderByStudentCodeAsc(sessionId);
        List<Integer> distances = new ArrayList<>();
        List<Integer> accuracies = new ArrayList<>();
        int missing = 0;

        for (AttendanceRecord r : records) {
            if ("AUTO_ABSENT".equals(r.getSource())) continue;
            if (r.getDistanceM() != null) {
                distances.add(r.getDistanceM());
            } else {
                missing++;
            }
            if (r.getAccuracyM() != null) {
                accuracies.add(r.getAccuracyM());
            }
        }

        int radius = session.getGeoRadiusM() != null ? session.getGeoRadiusM() : 25;
        int maxAcc = session.getGeoMaxAccuracyM() != null ? session.getGeoMaxAccuracyM() : Math.max(30, radius * 2);
        return computeStats(distances, accuracies, missing, radius, maxAcc);
    }

    @Transactional(readOnly = true)
    public GeoStatsResponseDto getExamGeoStats(Long examId, Long teacherId) {
        Exam exam = examRepository.findByIdAndDeletedAtIsNull(examId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bài thi"));
        CourseSection cs = courseSectionRepository.findById(exam.getCourseSectionId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy lớp học phần"));
        if (!cs.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.FORBIDDEN, "Không có quyền xem thống kê GPS của bài thi này");
        }

        List<ExamAttempt> attempts = examAttemptRepository.findByExamIdOrderByJoinedAtAsc(examId);
        List<Integer> distances = new ArrayList<>();
        List<Integer> accuracies = new ArrayList<>();
        int missing = 0;

        for (ExamAttempt a : attempts) {
            if (a.getDistanceM() != null) {
                distances.add(a.getDistanceM());
            } else {
                missing++;
            }
            if (a.getAccuracyM() != null) {
                accuracies.add(a.getAccuracyM());
            }
        }

        int radius = exam.getGeoRadiusM() != null ? exam.getGeoRadiusM() : 25;
        int maxAcc = exam.getGeoMaxAccuracyM() != null ? exam.getGeoMaxAccuracyM() : Math.max(30, radius * 2);
        return computeStats(distances, accuracies, missing, radius, maxAcc);
    }

    private GeoStatsResponseDto computeStats(
            List<Integer> distances,
            List<Integer> accuracies,
            int missingCount,
            int radius,
            int maxAcc
    ) {
        Collections.sort(distances);
        Collections.sort(accuracies);

        int inRange = 0;
        int nearRange = 0;
        int outRange = 0;

        for (int d : distances) {
            if (d <= radius) inRange++;
            else if (d <= radius * 2) nearRange++;
            else outRange++;
        }

        Integer p50Dist = percentile(distances, 50);
        Integer p90Dist = percentile(distances, 90);
        Integer maxDist = distances.isEmpty() ? null : distances.get(distances.size() - 1);
        Integer p50Acc = percentile(accuracies, 50);
        Integer p90Acc = percentile(accuracies, 90);

        Integer suggestedRadius = radius;
        String suggestionText = "Phân bố GPS ổn định trong bán kính R=" + radius + "m.";

        if (!distances.isEmpty()) {
            double outRatio = (double) (nearRange + outRange) / distances.size();
            if (outRatio >= 0.30 && p90Dist != null && p90Dist > radius && p90Dist <= 250) {
                // Round up to nearest 5m
                suggestedRadius = Math.min(250, ((p90Dist + 9) / 5) * 5);
                suggestionText = String.format(
                        "Có %d/%d SV ở ngoài R=%dm (P90=%dm). Gợi ý mở rộng bán kính lên %dm để giảm duyệt tay.",
                        (nearRange + outRange), distances.size(), radius, p90Dist, suggestedRadius
                );
            }
        }

        List<GeoBucketDto> buckets = List.of(
                new GeoBucketDto("Trong vùng (<= " + radius + "m)", inRange),
                new GeoBucketDto("Vùng đệm (" + radius + ".." + (radius * 2) + "m)", nearRange),
                new GeoBucketDto("Ngoài vùng (> " + (radius * 2) + "m)", outRange),
                new GeoBucketDto("Thiếu GPS", missingCount)
        );

        return GeoStatsResponseDto.builder()
                .totalSamples(distances.size() + missingCount)
                .configuredRadiusM(radius)
                .configuredMaxAccuracyM(maxAcc)
                .p50DistanceM(p50Dist)
                .p90DistanceM(p90Dist)
                .maxDistanceM(maxDist)
                .p50AccuracyM(p50Acc)
                .p90AccuracyM(p90Acc)
                .inRangeCount(inRange)
                .nearRangeCount(nearRange)
                .outOfRangeCount(outRange)
                .missingGpsCount(missingCount)
                .suggestedRadiusM(suggestedRadius)
                .suggestionText(suggestionText)
                .buckets(buckets)
                .build();
    }

    private Integer percentile(List<Integer> sorted, int p) {
        if (sorted == null || sorted.isEmpty()) return null;
        int idx = (int) Math.ceil((p / 100.0) * sorted.size()) - 1;
        idx = Math.max(0, Math.min(sorted.size() - 1, idx));
        return sorted.get(idx);
    }
}
