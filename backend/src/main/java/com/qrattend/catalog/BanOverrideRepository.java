package com.qrattend.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BanOverrideRepository extends JpaRepository<BanOverride, Long> {

    Optional<BanOverride> findByCourseSectionIdAndStudentId(Long courseSectionId, Long studentId);

    boolean existsByCourseSectionIdAndStudentId(Long courseSectionId, Long studentId);

    void deleteByCourseSectionIdAndStudentId(Long courseSectionId, Long studentId);

    List<BanOverride> findByCourseSectionId(Long courseSectionId);
}
