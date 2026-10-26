package com.qrattend.catalog;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FacultyRepository extends JpaRepository<Faculty, Long> {

    Optional<Faculty> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);

    @Query("SELECT f FROM Faculty f WHERE :q IS NULL OR :q = '' " +
           "OR LOWER(f.code) LIKE LOWER(CONCAT('%', :q, '%')) " +
           "OR LOWER(f.name) LIKE LOWER(CONCAT('%', :q, '%'))")
    Page<Faculty> search(@Param("q") String q, Pageable pageable);

    @Query("SELECT f FROM Faculty f ORDER BY f.name ASC")
    List<Faculty> findAllOrderByName();
}
