package com.qrattend.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByFacultyId(Long facultyId);

    @Query("SELECT u.facultyId, COUNT(u) FROM User u WHERE u.facultyId IN :ids GROUP BY u.facultyId")
    java.util.List<Object[]> countByFacultyIds(@Param("ids") java.util.Collection<Long> ids);

    @Query("SELECT u FROM User u WHERE " +
           "(:query IS NULL OR :query = '' OR LOWER(u.username) LIKE LOWER(CONCAT('%', :query, '%')) OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :query, '%')) OR LOWER(u.email) LIKE LOWER(CONCAT('%', :query, '%'))) " +
           "AND (:role IS NULL OR :role = '' OR u.role = :role) " +
           "AND (:status IS NULL OR :status = '' OR u.status = :status)")
    Page<User> searchUsers(
            @Param("query") String query,
            @Param("role") String role,
            @Param("status") String status,
            Pageable pageable
    );
}
