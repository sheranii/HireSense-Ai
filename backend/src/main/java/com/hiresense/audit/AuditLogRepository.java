package com.hiresense.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @Query("""
            select a from AuditLog a
            where (cast(:action as string) is null or a.action = cast(:action as string))
              and (:actorId is null or a.actorId = :actorId)
            """)
    Page<AuditLog> search(@Param("action") String action, @Param("actorId") UUID actorId, Pageable pageable);
}
