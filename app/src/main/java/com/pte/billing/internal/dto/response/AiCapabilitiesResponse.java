package com.pte.billing.internal.dto.response;

/**
 * Which AI features are on right now (deployment flag and the platform admin's switch together), so every client can
 * lock an AI entry point before a person starts something that would be refused.
 */
public record AiCapabilitiesResponse(boolean questionGeneration, boolean examScoring, boolean practiceScoring,
                                     boolean chat) {
}
