/**
 * AI providers, models and keys set by the platform admin. Other modules reach it only through
 * {@link com.pte.shared.ai.AiConnections}; keys are stored encrypted and never leave this module except inside the
 * connection a caller asked for.
 */
@org.springframework.modulith.ApplicationModule(
        displayName = "AI configuration",
        allowedDependencies = {"shared", "identity"})
package com.pte.aiconfig;
