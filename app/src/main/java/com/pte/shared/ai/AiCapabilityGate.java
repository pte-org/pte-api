package com.pte.shared.ai;

/** Determines whether an AI capability is effectively enabled (env AND setting). */
public interface AiCapabilityGate {
    /**
     * Check if an AI capability is enabled.
     * Effective enablement = environment flag AND platform setting.
     * If the setting read fails (e.g. transaction rollback-only), returns true (enabled) with a warning log
     * to avoid disabling AI features due to infrastructure issues.
     *
     * @param capability the capability to check
     * @return true if the capability is effectively enabled, false otherwise
     */
    boolean isEnabled(AiCapability capability);
}
