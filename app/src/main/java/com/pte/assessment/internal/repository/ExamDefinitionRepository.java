package com.pte.assessment.internal.repository;

import com.pte.assessment.domain.ExamDefinition;
import com.pte.assessment.domain.enums.ExamDefinitionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExamDefinitionRepository extends JpaRepository<ExamDefinition, Long> {

    @EntityGraph(attributePaths = "items")
    Optional<ExamDefinition> findWithItemsByPublicId(UUID publicId);

    @EntityGraph(attributePaths = "items")
    @Query("SELECT DISTINCT t FROM ExamDefinition t WHERE t.publicId IN :publicIds")
    List<ExamDefinition> findAllWithItemsByPublicIds(@Param("publicIds") List<UUID> publicIds);

    /** The platform default template in {@code status}; host templates are never returned. */
    @EntityGraph(attributePaths = "items")
    Optional<ExamDefinition> findWithItemsByStatusAndTenantIdIsNull(ExamDefinitionStatus status);

    @EntityGraph(attributePaths = "items")
    Optional<ExamDefinition> findWithItemsByPublicIdAndTenantIdIsNull(UUID publicId);

    @EntityGraph(attributePaths = "items")
    Optional<ExamDefinition> findWithItemsByPublicIdAndTenantId(UUID publicId, UUID tenantId);

    /** Platform default templates only (admin console). */
    List<ExamDefinition> findAllByTenantIdIsNullOrderByVersionDesc();

    @EntityGraph(attributePaths = "items")
    List<ExamDefinition> findAllByTenantIdOrderByVersionDesc(UUID tenantId);

    /** ACTIVE versions of one host template family; activating a newer version retires them. */
    @EntityGraph(attributePaths = "items")
    List<ExamDefinition> findAllWithItemsByTenantIdAndCodeAndStatus(UUID tenantId, String code,
            ExamDefinitionStatus status);

    /** The last version number of the platform's matrices, whatever their code; 0 when there is none. */
    @Query("SELECT COALESCE(MAX(t.version), 0) FROM ExamDefinition t WHERE t.tenantId IS NULL")
    int findMaxPlatformVersion();

    /** The last version number among one organisation's matrices; 0 when it has none. */
    @Query("SELECT COALESCE(MAX(t.version), 0) FROM ExamDefinition t WHERE t.tenantId = :tenantId")
    int findMaxTenantVersion(@Param("tenantId") UUID tenantId);

    /** Highest version of one code family; 0 means the code is not used yet. */
    @Query("SELECT COALESCE(MAX(t.version), 0) FROM ExamDefinition t WHERE t.code = :code")
    int findMaxVersionByCode(@Param("code") String code);

    /**
     * Locks every row sharing {@code code} before {@code activate}/
     * {@code cloneToDraft} read the current ACTIVE row or compute
     * {@code max(version)} — closes the TOCTOU window between two concurrent
     * admin calls for the same template family (see phase-01 Risks).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM ExamDefinition t WHERE t.code = :code")
    List<ExamDefinition> findAllByCodeForUpdate(@Param("code") String code);
}
