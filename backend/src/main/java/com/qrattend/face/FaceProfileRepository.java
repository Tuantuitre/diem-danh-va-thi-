package com.qrattend.face;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FaceProfileRepository extends JpaRepository<FaceProfile, Long> {

    Optional<FaceProfile> findByStudentCodeIgnoreCase(String studentCode);

    boolean existsByStudentCodeIgnoreCase(String studentCode);

    List<FaceProfile> findByStudentCodeIn(List<String> studentCodes);
}
