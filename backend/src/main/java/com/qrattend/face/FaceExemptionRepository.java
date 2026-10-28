package com.qrattend.face;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FaceExemptionRepository extends JpaRepository<FaceExemption, Long> {

    Optional<FaceExemption> findByStudentCodeIgnoreCaseAndCourseSectionId(String studentCode, Long courseSectionId);

    List<FaceExemption> findByCourseSectionIdOrderByCreatedAtDesc(Long courseSectionId);

    List<FaceExemption> findByCourseSectionIdIn(List<Long> courseSectionIds);
}
