package com.payledger.repository;

import com.payledger.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.UUID;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    @Query("SELECT a FROM AuditLog a LEFT JOIN FETCH a.user u " +
           "WHERE (:userId IS NULL OR u.id = :userId) " +
           "AND (:search IS NULL OR " +
           "     LOWER(a.action) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           "     LOWER(a.details) LIKE LOWER(CONCAT('%', :search, '%')))")
    Page<AuditLog> findAuditLogs(
            @Param("userId") UUID userId,
            @Param("search") String search,
            Pageable pageable
    );
}
