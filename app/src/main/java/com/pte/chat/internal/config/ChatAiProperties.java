package com.pte.chat.internal.config;

import com.pte.chat.internal.constant.ChatConstants;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

/**
 * Student chat settings. Application configuration aliases the provider URL, key and model to question
 * generation; chat retains its own quota and concurrency limits. Nothing here is checked
 * while {@code enabled} is false, see {@link ChatAiPropertiesValidator}.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = ChatConstants.PROPERTY_PREFIX)
public class ChatAiProperties {

    private boolean enabled = false;
    private String apiKey = "";
    private String model = "";
    /** The OpenAI-compatible provider's address; application.yml points it at the AI gateway. */
    private String baseUrl = "";
    private double temperature = 0.2;
    private int maxTokens = 800;
    private int connectTimeoutMs = 2_000;
    private int readTimeoutMs = 30_000;
    /**
     * Questions per student per day; 0 = unlimited. The admin setting {@code chat_daily_limit} wins; this
     * ({@code CHAT_AI_DAILY_LIMIT}) is the fallback.
     */
    private int dailyLimit = 20;
    private int maxInputChars = 1_000;
    private int historySize = 6;
    private int maxConcurrent = 20;
    /** Used only for the admin cost estimate; update when the provider changes the price of the pinned model. */
    private BigDecimal priceInputPerMillionUsd = new BigDecimal("0.10");
    private BigDecimal priceOutputPerMillionUsd = new BigDecimal("0.40");
}
