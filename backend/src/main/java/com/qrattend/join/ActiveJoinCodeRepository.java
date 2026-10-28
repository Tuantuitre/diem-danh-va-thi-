package com.qrattend.join;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ActiveJoinCodeRepository extends JpaRepository<ActiveJoinCode, String> {

    Optional<ActiveJoinCode> findByKindAndRefId(String kind, Long refId);

    @Modifying
    @Query("DELETE FROM ActiveJoinCode a WHERE a.kind = :kind AND a.refId = :refId")
    void deleteByKindAndRefId(@Param("kind") String kind, @Param("refId") Long refId);
}
