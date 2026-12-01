package com.pte.aiconfig.internal.service;

import com.pte.aiconfig.internal.config.AiConfigProperties;
import com.pte.aiconfig.internal.domain.AiProvider;
import com.pte.aiconfig.internal.exception.AiConfigException;
import com.pte.aiconfig.internal.repository.AiProviderRepository;
import com.pte.aiconfig.internal.snapshot.ProviderKeyCodec;
import com.pte.identity.IdentityService;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProviderKeyRevealServiceTest {

    private static final String KEY = "sk-very-secret-9f3e";
    private static final CurrentUser ADMIN = new CurrentUser(UUID.randomUUID(), null, List.of("PLATFORM_ADMIN"));

    private final AiProviderRepository providers = mock(AiProviderRepository.class);
    private final IdentityService identity = mock(IdentityService.class);
    private final AuditLogService audit = mock(AuditLogService.class);
    private final UUID providerId = UUID.randomUUID();
    private ProviderKeyRevealService service;

    @BeforeEach
    void setUp() {
        AiConfigProperties properties = new AiConfigProperties();
        properties.setMasterKey(Base64.getEncoder().encodeToString(new byte[32]));
        ProviderKeyCodec keys = new ProviderKeyCodec(properties);
        AiProvider provider = new AiProvider();
        provider.setName("Capstone");
        keys.store(provider, KEY);
        when(providers.findByPublicIdAndDeletedFalse(providerId)).thenReturn(Optional.of(provider));
        service = new ProviderKeyRevealService(providers, keys, identity, audit);
    }

    @Test
    void aWrongPasswordShowsNothingAndLeavesNoAuditEntry() {
        when(identity.verifyPassword(ADMIN.userId(), "wrong")).thenReturn(false);

        assertThatThrownBy(() -> service.reveal(providerId, "wrong", ADMIN))
                .isInstanceOf(AiConfigException.class).hasMessage("AI_REAUTH_FAILED");
        verify(audit, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void theRightPasswordShowsTheKeyAndAuditsTheRevealWithoutIt() {
        when(identity.verifyPassword(ADMIN.userId(), "pw")).thenReturn(true);

        var response = service.reveal(providerId, "pw", ADMIN);

        assertThat(response.apiKey()).isEqualTo(KEY);
        assertThat(response.toString()).doesNotContain(KEY);
        ArgumentCaptor<String> summary = ArgumentCaptor.forClass(String.class);
        verify(audit).record(eq(ADMIN), eq("AI_PROVIDER"), eq(providerId.toString()), eq("KEY_REVEALED"),
                summary.capture());
        assertThat(summary.getValue()).doesNotContain(KEY);
    }
}
