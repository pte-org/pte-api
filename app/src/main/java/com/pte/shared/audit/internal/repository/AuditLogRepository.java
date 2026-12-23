package com.pte.shared.audit.internal.repository;

import com.pte.shared.audit.domain.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {

    /** One aggregate's trail for a single action, newest first; the id breaks ties for equal timestamps. */
    Page<AuditLog> findByTenantIdAndAggregateTypeAndAggregateIdAndActionOrderByCreatedAtDescIdDesc(
            UUID tenantId, String aggregateType, String aggregateId, String action, Pageable pageable);

    /** One aggregate's whole trail across actions, newest first. */
    Page<AuditLog> findByTenantIdAndAggregateTypeAndAggregateIdOrderByCreatedAtDescIdDesc(
            UUID tenantId, String aggregateType, String aggregateId, Pageable pageable);

    Page<AuditLog> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);

    /** Newest rows of the tenant without a count query (the page size bounds the result). */
    List<AuditLog> findByTenantIdAndDeletedFalseOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);

    Page<AuditLog> findByTenantIdAndAggregateTypeOrderByCreatedAtDesc(UUID tenantId, String aggregateType,
            Pageable pageable);

    /** A platform-level row by public id; tenant rows are never returned through the platform scope. */
    Optional<AuditLog> findByPublicIdAndTenantIdIsNull(UUID publicId);
}
