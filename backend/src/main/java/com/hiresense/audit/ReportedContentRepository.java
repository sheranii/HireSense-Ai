package com.hiresense.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReportedContentRepository extends JpaRepository<ReportedContent, Long> {
    Page<ReportedContent> findByStatus(String status, Pageable pageable);
}
