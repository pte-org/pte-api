package com.pte.reporting.internal.formula.version;

import com.pte.reporting.domain.SkillFormulaVersion;
import com.pte.reporting.domain.SkillFormulaVersion.Status;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SkillFormulaVersionRepository extends JpaRepository<SkillFormulaVersion, Long> {

    Optional<SkillFormulaVersion> findByPublicId(UUID publicId);

    List<SkillFormulaVersion> findAllByOrderByVersionNoDesc();

    /** At most one row matches ACTIVE (partial unique index); never call with another status. */
    Optional<SkillFormulaVersion> findByStatus(Status status);

    @Query(value = "select coalesce(max(version_no), 0) from skill_score_formulas", nativeQuery = true)
    int findMaxVersionNo();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from SkillFormulaVersion v where v.status = :status")
    Optional<SkillFormulaVersion> lockByStatus(@Param("status") Status status);

    /** Native, touching only the columns the V80 trigger allows on ACTIVE -> RETIRED. */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            update skill_score_formulas
               set status = 'RETIRED', retired_at = :now, updated_at = :now, lock_version = lock_version + 1
             where status = 'ACTIVE'
            """, nativeQuery = true)
    int retireActive(@Param("now") Instant now);
}
