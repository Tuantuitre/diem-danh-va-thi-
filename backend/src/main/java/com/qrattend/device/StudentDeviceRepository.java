package com.qrattend.device;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StudentDeviceRepository extends JpaRepository<StudentDevice, Long> {

    Optional<StudentDevice> findByStudentCodeIgnoreCaseAndDeviceId(String studentCode, String deviceId);

    List<StudentDevice> findByStudentCodeIgnoreCaseOrderByLastSeenAtDesc(String studentCode);

    List<StudentDevice> findByStudentCodeInOrderByLastSeenAtDesc(List<String> studentCodes);

    @Modifying
    @Query("DELETE FROM StudentDevice d WHERE LOWER(d.studentCode) = LOWER(:studentCode)")
    void deleteByStudentCodeIgnoreCase(@Param("studentCode") String studentCode);
}
