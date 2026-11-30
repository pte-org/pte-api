package com.pte.aiconfig.internal.config;

import com.pte.aiconfig.internal.constant.AiConfigConstants;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/** Deployment-owned settings of the AI configuration: the master key and the internal hosts providers may use. */
@Getter
@Setter
@ConfigurationProperties(prefix = AiConfigConstants.PROPERTY_PREFIX)
public class AiConfigProperties {

    /** Base64 of 32 bytes. Empty = keys cannot be stored; the environment's providers stay in use. */
    private String masterKey = "";
    /** Hosts a provider may use although they resolve to a private address (for example Kokoro on the Docker network). */
    private List<String> hostAllowlist = new ArrayList<>();

    public boolean hasMasterKey() {
        return masterKey != null && !masterKey.isBlank();
    }

    @Override
    public String toString() {
        return "AiConfigProperties[masterKey=" + (hasMasterKey() ? "****" : "") + ", hostAllowlist=" + hostAllowlist + "]";
    }
}
