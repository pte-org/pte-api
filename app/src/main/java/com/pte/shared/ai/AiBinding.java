package com.pte.shared.ai;

/**
 * A feature's main connection and, when it has one, the shared backup to try after a transient failure. The backup
 * is already left out when it would hit the same provider and model as the main one. {@code revision} changes with
 * every saved change, so callers can cache clients built from a binding.
 */
public record AiBinding(AiFeature feature, AiConnection primary, AiConnection backup, long revision) {

    public boolean hasBackup() {
        return backup != null;
    }
}
