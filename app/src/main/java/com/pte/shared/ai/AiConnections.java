package com.pte.shared.ai;

import java.util.Optional;

/** The provider and model each AI feature uses right now, as set by the platform admin (or seeded from the env). */
public interface AiConnections {

    /** Empty when the feature is not bound, for example no Azure provider for pronunciation scoring. */
    Optional<AiBinding> resolve(AiFeature feature);
}
