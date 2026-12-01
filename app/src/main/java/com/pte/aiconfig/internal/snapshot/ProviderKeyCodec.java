package com.pte.aiconfig.internal.snapshot;

import com.pte.aiconfig.internal.config.AiConfigProperties;
import com.pte.aiconfig.internal.constant.AiConfigConstants;
import com.pte.aiconfig.internal.crypto.SecretCipher;
import com.pte.aiconfig.internal.domain.AiProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Seals and opens provider keys with the master key. Without a master key nothing can be stored, and the environment's
 * providers stay in use. A key that cannot be opened (wrong master key) is treated as missing, so the feature fails
 * authentication and the admin re-enters it, instead of the app failing to start.
 */
@Component
public class ProviderKeyCodec {

    private static final Logger LOG = LoggerFactory.getLogger(ProviderKeyCodec.class);

    private final SecretCipher cipher;

    public ProviderKeyCodec(AiConfigProperties properties) {
        this.cipher = properties.hasMasterKey() ? SecretCipher.fromBase64(properties.getMasterKey()) : null;
    }

    public boolean canSeal() {
        return cipher != null;
    }

    /** Stores the key sealed with its last characters, or clears both for an empty key. */
    public void store(AiProvider provider, String plainKey) {
        if (plainKey == null || plainKey.isBlank()) {
            provider.setApiKeyCiphertext(null);
            provider.setApiKeyLast4(null);
            return;
        }
        String key = plainKey.strip();
        provider.setApiKeyCiphertext(cipher.encrypt(key));
        provider.setApiKeyLast4(key.substring(Math.max(0, key.length() - AiConfigConstants.KEY_LAST_CHARS)));
    }

    public String open(AiProvider provider) {
        if (provider.getApiKeyCiphertext() == null || cipher == null) {
            return "";
        }
        try {
            return cipher.decrypt(provider.getApiKeyCiphertext());
        } catch (IllegalStateException ex) {
            LOG.warn("AI provider key cannot be opened with the current master key: provider={}", provider.getName());
            return "";
        }
    }
}
