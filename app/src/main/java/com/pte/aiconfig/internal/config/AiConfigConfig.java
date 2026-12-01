package com.pte.aiconfig.internal.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Registers {@code aiconfig.*}. A malformed master key stops startup in {@code ProviderKeyCodec}, never silently. */
@Configuration
@EnableConfigurationProperties(AiConfigProperties.class)
public class AiConfigConfig {
}
