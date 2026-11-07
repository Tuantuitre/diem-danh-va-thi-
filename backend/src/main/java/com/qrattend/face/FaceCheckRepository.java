package com.qrattend.face;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface FaceCheckRepository extends JpaRepository<FaceCheck, Long> {

    Optional<FaceCheck> findTopByKindAndRefIdOrderByCheckedAtDesc(String kind, Long refId);

    List<FaceCheck> findByKindAndRefIdIn(String kind, List<Long> refIds);

    List<FaceCheck> findByStudentCodeIgnoreCaseOrderByCheckedAtDesc(String studentCode);

    @Modifying
    @Query("DELETE FROM FaceCheck fc WHERE fc.kind IN :kinds AND fc.refId = :refId")
    void deleteByKindInAndRefId(@Param("kinds") Collection<String> kinds, @Param("refId") Long refId);
}
