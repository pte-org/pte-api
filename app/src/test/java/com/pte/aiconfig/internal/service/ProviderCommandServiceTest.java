package com.pte.aiconfig.internal.service;

import com.pte.aiconfig.AiConnectionsService;
import com.pte.aiconfig.internal.config.AiConfigProperties;
import com.pte.aiconfig.internal.domain.AiFeatureBinding;
import com.pte.aiconfig.internal.domain.AiProvider;
import com.pte.aiconfig.internal.dto.ProviderRequest;
import com.pte.aiconfig.internal.exception.AiConfigException;
import com.pte.aiconfig.internal.probe.ProbeResult;
import com.pte.aiconfig.internal.repository.AiConfigRevisionRepository;
import com.pte.aiconfig.internal.repository.AiFeatureBindingRepository;
import com.pte.aiconfig.internal.repository.AiProviderRepository;
import com.pte.aiconfig.internal.snapshot.ProviderKeyCodec;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;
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

class ProviderCommandServiceTest {

    private static final String KEY = "sk-very-secret-9f3e";
    private static final CurrentUser ADMIN = new CurrentUser(UUID.randomUUID(), null, List.of("PLATFORM_ADMIN"));

    private final AiProviderRepository providers = mock(AiProviderRepository.class);
    private final AiFeatureBindingRepository bindings = mock(AiFeatureBindingRepository.class);
    private final ProviderTestService tests = mock(ProviderTestService.class);
    private final AuditLogService audit = mock(AuditLogService.class);
    private ProviderKeyCodec keys;
    private ProviderCommandService service;

    @BeforeEach
    void setUp() {
        AiConfigProperties properties = new AiConfigProperties();
        properties.setMasterKey(Base64.getEncoder().encodeToString(new byte[32]));
        keys = new ProviderKeyCodec(properties);
        service = new ProviderCommandService(providers, bindings, mock(AiConfigRevisionRepository.class), keys, tests,
                audit, mock(AiConnectionsService.class), new ProviderQueryService(providers, bindings));
        when(providers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static ProviderRequest gateway() {
        return new ProviderRequest("Backup combo", AiProviderKind.OPENAI_COMPATIBLE, "https://gateway.example/v1", null,
                KEY, "combo-1");
    }

    @Test
    void aFailedConnectionTestSavesNothing() {
        when(tests.run(any())).thenReturn(ProbeResult.failed(12, "UNAUTHORIZED"));

        assertThatThrownBy(() -> service.create(gateway(), ADMIN))
                .isInstanceOf(AiConfigException.class).hasMessage("AI_PROVIDER_TEST_FAILED");
        verify(providers, never()).save(any());
    }

    @Test
    void aSavedKeyIsSealedShownOnlyByItsLastCharactersAndNeverAudited() {
        when(tests.run(any())).thenReturn(ProbeResult.ok(30, "combo-1"));

        var response = service.create(gateway(), ADMIN);

        ArgumentCaptor<AiProvider> saved = ArgumentCaptor.forClass(AiProvider.class);
        verify(providers).save(saved.capture());
        assertThat(saved.getValue().getApiKeyCiphertext()).doesNotContain(KEY);
        assertThat(keys.open(saved.getValue())).isEqualTo(KEY);
        assertThat(response.keyLast4()).isEqualTo("9f3e");
        assertThat(response.toString()).doesNotContain(KEY);
        ArgumentCaptor<String> summary = ArgumentCaptor.forClass(String.class);
        verify(audit).record(eq(ADMIN), eq("AI_PROVIDER"), any(), eq("CREATED"), summary.capture());
        assertThat(summary.getValue()).contains("api_key: changed").doesNotContain(KEY);
    }

    @Test
    void renamingNeedsNoTestWhileANewKeyIsTestedBeforeItIsKept() {
        AiProvider existing = new AiProvider();
        existing.setName("Capstone");
        existing.setKind(AiProviderKind.OPENAI_COMPATIBLE);
        existing.setBaseUrl("https://gateway.example/v1");
        UUID id = UUID.randomUUID();
        when(providers.findByPublicIdAndDeletedFalse(id)).thenReturn(Optional.of(existing));

        service.update(id, new ProviderRequest("Capstone main", AiProviderKind.OPENAI_COMPATIBLE, null, null, null, null),
                ADMIN);
        assertThat(existing.getName()).isEqualTo("Capstone main");
        verify(tests, never()).run(any());

        when(tests.run(any())).thenReturn(ProbeResult.failed(12, "UNAUTHORIZED"));
        assertThatThrownBy(() -> service.update(id, new ProviderRequest("Capstone main",
                AiProviderKind.OPENAI_COMPATIBLE, null, null, "new-key", "m"), ADMIN))
                .hasMessage("AI_PROVIDER_TEST_FAILED");
        assertThat(existing.getApiKeyCiphertext()).isNull();
    }

    @Test
    void aProviderInUseCannotBeDeleted() {
        AiProvider existing = new AiProvider();
        existing.setId(7L);
        UUID id = UUID.randomUUID();
        when(providers.findByPublicIdAndDeletedFalse(id)).thenReturn(Optional.of(existing));
        AiFeatureBinding chat = new AiFeatureBinding();
        chat.setFeature(AiFeature.CHAT);
        when(bindings.findUsing(7L)).thenReturn(List.of(chat));

        assertThatThrownBy(() -> service.delete(id, ADMIN)).hasMessage("AI_PROVIDER_IN_USE");
        assertThat(existing.isDeleted()).isFalse();
    }

    @Test
    void aProviderThatIsOnlyABackupIsInUseToo() {
        AiProvider existing = new AiProvider();
        existing.setId(8L);
        UUID id = UUID.randomUUID();
        when(providers.findByPublicIdAndDeletedFalse(id)).thenReturn(Optional.of(existing));
        AiFeatureBinding chat = new AiFeatureBinding();
        chat.setFeature(AiFeature.CHAT);
        chat.setProviderId(1L);
        chat.setBackupProviderId(8L);
        when(bindings.findByProviderIdOrBackupProviderId(8L, 8L)).thenReturn(List.of(chat));
        when(bindings.findUsing(8L)).thenCallRealMethod();

        assertThatThrownBy(() -> service.delete(id, ADMIN)).hasMessage("AI_PROVIDER_IN_USE");
        assertThat(existing.isDeleted()).isFalse();
    }

    @Test
    void azureNeedsARegionAndNoAddress() {
        assertThatThrownBy(() -> service.create(new ProviderRequest("Azure", AiProviderKind.AZURE_SPEECH,
                "https://x.example", null, "k", null), ADMIN)).hasMessage("AI_PROVIDER_FIELDS_INVALID");
    }
}
