package com.pte.aiconfig.internal.service;

import com.pte.aiconfig.internal.constant.AiConfigConstants;
import com.pte.aiconfig.internal.domain.AiProvider;
import com.pte.aiconfig.internal.dto.KeyRevealResponse;
import com.pte.aiconfig.internal.exception.AiConfigException;
import com.pte.aiconfig.internal.repository.AiProviderRepository;
import com.pte.aiconfig.internal.snapshot.ProviderKeyCodec;
import com.pte.identity.IdentityService;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Shows a stored key to the admin who asks, after their password is confirmed, so someone at an unattended signed-in
 * browser cannot copy it. Every reveal is audited, without the key.
 */
@Service
public class ProviderKeyRevealService {

    private final AiProviderRepository providers;
    private final ProviderKeyCodec keys;
    private final IdentityService identity;
    private final AuditLogService audit;

    public ProviderKeyRevealService(AiProviderRepository providers, ProviderKeyCodec keys, IdentityService identity,
                                    AuditLogService audit) {
        this.providers = providers;
        this.keys = keys;
        this.identity = identity;
        this.audit = audit;
    }

    @Transactional
    public KeyRevealResponse reveal(UUID providerId, String currentPassword, CurrentUser caller) {
        if (!identity.verifyPassword(caller.userId(), currentPassword)) {
            throw new AiConfigException(HttpStatus.FORBIDDEN, AiConfigConstants.AI_REAUTH_FAILED);
        }
        AiProvider provider = providers.findByPublicIdAndDeletedFalse(providerId)
                .orElseThrow(() -> new AiConfigException(HttpStatus.NOT_FOUND, AiConfigConstants.AI_PROVIDER_NOT_FOUND));
        String key = keys.open(provider);
        if (key.isEmpty()) {
            throw new AiConfigException(HttpStatus.NOT_FOUND, AiConfigConstants.AI_PROVIDER_KEY_MISSING);
        }
        audit.record(caller, AiConfigConstants.AUDIT_AGGREGATE_PROVIDER, providerId.toString(),
                AiConfigConstants.AUDIT_KEY_REVEALED, provider.getName());
        return new KeyRevealResponse(key);
    }
}
