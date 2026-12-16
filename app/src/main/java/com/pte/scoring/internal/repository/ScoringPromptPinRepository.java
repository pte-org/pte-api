package com.pte.scoring.internal.repository;

import com.pte.scoring.domain.ExamSessionPromptPin;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ScoringPromptPinRepository extends JpaRepository<ExamSessionPromptPin, Long> {

    @Query("""
            SELECT pin.promptVersionPublicId FROM ExamSessionPromptPin pin
            WHERE pin.tenantId = :tenantId AND pin.sessionPublicId = :sessionPublicId AND pin.promptKey = :promptKey
            """)
    Optional<UUID> findPinnedVersion(@Param("tenantId") UUID tenantId,
                                     @Param("sessionPublicId") UUID sessionPublicId,
                                     @Param("promptKey") String promptKey);

    /**
     * Pins {@code promptVersionPublicId} unless the session already has a pin for the key. Two workers scoring the
     * same session at once both land here; the unique key keeps the first, and neither transaction fails.
     */
    @Modifying
    @Query(value = """
            INSERT INTO exam_session_prompt_pins (public_id, created_at, updated_at, deleted, tenant_id,
                                                  session_public_id, prompt_key, prompt_version_public_id)
            VALUES (:publicId, :now, :now, FALSE, :tenantId, :sessionPublicId, :promptKey, :promptVersionPublicId)
            ON CONFLICT (tenant_id, session_public_id, prompt_key) DO NOTHING
            """, nativeQuery = true)
    void insertIfAbsent(@Param("publicId") UUID publicId, @Param("now") Instant now,
                        @Param("tenantId") UUID tenantId, @Param("sessionPublicId") UUID sessionPublicId,
                        @Param("promptKey") String promptKey,
                        @Param("promptVersionPublicId") UUID promptVersionPublicId);
}
