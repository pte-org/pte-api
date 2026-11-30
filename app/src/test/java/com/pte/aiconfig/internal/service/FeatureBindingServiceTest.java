package com.pte.aiconfig.internal.service;

import com.pte.aiconfig.AiConnectionsService;
import com.pte.aiconfig.internal.domain.AiFeatureBinding;
import com.pte.aiconfig.internal.domain.AiProvider;
import com.pte.aiconfig.internal.dto.BackupRequest;
import com.pte.aiconfig.internal.dto.FeatureBindingRequest;
import com.pte.aiconfig.internal.repository.AiConfigRevisionRepository;
import com.pte.aiconfig.internal.repository.AiFeatureBindingRepository;
import com.pte.aiconfig.internal.repository.AiProviderRepository;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FeatureBindingServiceTest {

    private static final CurrentUser ADMIN = new CurrentUser(UUID.randomUUID(), null, List.of("PLATFORM_ADMIN"));

    private final AiFeatureBindingRepository bindings = mock(AiFeatureBindingRepository.class);
    private final AiProviderRepository providers = mock(AiProviderRepository.class);
    private final AiConfigRevisionRepository revisions = mock(AiConfigRevisionRepository.class);
    private final AiConnectionsService connections = mock(AiConnectionsService.class);
    private final FeatureBindingService service = new FeatureBindingService(bindings, providers, revisions, connections,
            new InMemoryAiCallMonitor(Clock.systemUTC()), mock(AuditLogService.class));

    private UUID provider(AiProviderKind kind, long id) {
        AiProvider provider = new AiProvider();
        provider.setId(id);
        provider.setName("p" + id);
        provider.setKind(kind);
        UUID publicId = UUID.randomUUID();
        when(providers.findByPublicIdAndDeletedFalse(publicId)).thenReturn(Optional.of(provider));
        return publicId;
    }

    @Test
    void aModelChangeIsSavedAndBumpsTheRevision() {
        UUID gateway = provider(AiProviderKind.OPENAI_COMPATIBLE, 1);
        when(bindings.findByFeature(AiFeature.CHAT)).thenReturn(Optional.empty());

        service.bind(AiFeature.CHAT, new FeatureBindingRequest(gateway, " gpt-x "), ADMIN);

        ArgumentCaptor<AiFeatureBinding> saved = ArgumentCaptor.forClass(AiFeatureBinding.class);
        verify(bindings).save(saved.capture());
        assertThat(saved.getValue().getModel()).isEqualTo("gpt-x");
        assertThat(saved.getValue().getProviderId()).isEqualTo(1L);
        verify(revisions, atLeastOnce()).bump();
        verify(connections, atLeastOnce()).invalidate();
    }

    @Test
    void aProviderOfTheWrongKindOrAMissingModelIsRefused() {
        UUID azure = provider(AiProviderKind.AZURE_SPEECH, 2);
        UUID gateway = provider(AiProviderKind.OPENAI_COMPATIBLE, 3);

        assertThatThrownBy(() -> service.bind(AiFeature.CHAT, new FeatureBindingRequest(azure, "m"), ADMIN))
                .hasMessage("AI_PROVIDER_KIND_MISMATCH");
        assertThatThrownBy(() -> service.bind(AiFeature.SCORING_TEXT, new FeatureBindingRequest(gateway, null), ADMIN))
                .hasMessage("AI_MODEL_REQUIRED");
    }

    @Test
    void thePictureSlotTakesAModelOnlyAndTheBackupSlotsAreSetThroughTheBackupCall() {
        when(bindings.findByFeature(any())).thenReturn(Optional.empty());

        service.bind(AiFeature.GENERATION_PICTURE, new FeatureBindingRequest(null, "gpt-image-2"), ADMIN);

        ArgumentCaptor<AiFeatureBinding> saved = ArgumentCaptor.forClass(AiFeatureBinding.class);
        verify(bindings).save(saved.capture());
        assertThat(saved.getValue().getProviderId()).isNull();
        assertThatThrownBy(() -> service.bind(AiFeature.BACKUP_TEXT, new FeatureBindingRequest(null, "m"), ADMIN))
                .hasMessage("AI_FEATURE_NOT_BINDABLE");
    }

    @Test
    void theBackupMustBeAGatewayAndSetsBothModels() {
        UUID gateway = provider(AiProviderKind.OPENAI_COMPATIBLE, 4);
        UUID kokoro = provider(AiProviderKind.KOKORO, 5);
        when(bindings.findByFeature(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.bindBackup(new BackupRequest(kokoro, "m", null), ADMIN))
                .hasMessage("AI_PROVIDER_KIND_MISMATCH");
        service.bindBackup(new BackupRequest(gateway, "combo", "img"), ADMIN);

        ArgumentCaptor<AiFeatureBinding> saved = ArgumentCaptor.forClass(AiFeatureBinding.class);
        verify(bindings, atLeastOnce()).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(AiFeatureBinding::getFeature)
                .containsExactly(AiFeature.BACKUP_TEXT, AiFeature.BACKUP_PICTURE);
    }

    @Test
    void pronunciationMayBeUnboundButChatMayNot() {
        AiFeatureBinding audio = new AiFeatureBinding();
        audio.setFeature(AiFeature.SCORING_AUDIO);
        when(bindings.findByFeature(AiFeature.SCORING_AUDIO)).thenReturn(Optional.of(audio));

        service.bind(AiFeature.SCORING_AUDIO, new FeatureBindingRequest(null, null), ADMIN);

        verify(bindings).delete(audio);
        assertThatThrownBy(() -> service.bind(AiFeature.CHAT, new FeatureBindingRequest(null, "m"), ADMIN))
                .isInstanceOf(RuntimeException.class);
    }
}
