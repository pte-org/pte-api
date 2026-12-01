package com.pte.aiconfig.internal.config;

import com.pte.aiconfig.internal.constant.AiConfigConstants;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Deployment-owned settings of the AI configuration: the master key that encrypts the stored provider keys. */
@Getter
@Setter
@ConfigurationProperties(prefix = AiConfigConstants.PROPERTY_PREFIX)
public class AiConfigProperties {

    /** Base64 of 32 bytes. Empty = keys cannot be stored; the environment's providers stay in use. */
    private String masterKey = "";

    public boolean hasMasterKey() {
        return masterKey != null && !masterKey.isBlank();
    }

    @Override
    public String toString() {
        return "AiConfigProperties[masterKey=" + (hasMasterKey() ? "****" : "") + "]";
    }
}
