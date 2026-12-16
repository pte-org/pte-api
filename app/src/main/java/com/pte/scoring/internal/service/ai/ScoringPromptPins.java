package com.pte.scoring.internal.service.ai;

import java.util.Optional;
import java.util.UUID;

/** Which stored scoring prompt version the answers of one exam session are sent, per prompt key. */
@FunctionalInterface
public interface ScoringPromptPins {

    /**
     * The version the session is pinned to for {@code promptKey}, pinning the version in use now when the session
     * has none yet. Empty when no prompt is stored for the key: the scorer then sends its catalog-built text.
     */
    Optional<UUID> pin(UUID tenantId, UUID sessionPublicId, String promptKey);
}
