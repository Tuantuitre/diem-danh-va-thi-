package com.qrattend.face;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FaceCheckRepository extends JpaRepository<FaceCheck, Long> {

    Optional<FaceCheck> findTopByKindAndRefIdOrderByCheckedAtDesc(String kind, Long refId);

    List<FaceCheck> findByKindAndRefIdIn(String kind, List<Long> refIds);

    List<FaceCheck> findByStudentCodeIgnoreCaseOrderByCheckedAtDesc(String studentCode);
}
