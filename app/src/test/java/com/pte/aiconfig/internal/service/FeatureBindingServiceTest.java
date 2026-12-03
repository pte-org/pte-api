package com.pte.aiconfig.internal.service;

import com.pte.aiconfig.AiConnectionsService;
import com.pte.aiconfig.internal.domain.AiFeatureBinding;
import com.pte.aiconfig.internal.domain.AiProvider;
import com.pte.aiconfig.internal.dto.FeatureBindingRequest;
import com.pte.aiconfig.internal.dto.TextBackupRequest;
import com.pte.aiconfig.internal.repository.AiConfigRevisionRepository;
import com.pte.aiconfig.internal.repository.AiFeatureBindingRepository;
import com.pte.aiconfig.internal.repository.AiProviderRepository;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FeatureBindingServiceTest {

    private static final CurrentUser ADMIN = new CurrentUser(UUID.randomUUID(), null, List.of("PLATFORM_ADMIN"));

    private final AiFeatureBindingRepository bindings = mock(AiFeatureBindingRepository.class);
    private final AiProviderRepository providers = mock(AiProviderRepository.class);
    private final AiConfigRevisionRepository revisions = mock(AiConfigRevisionRepository.class);
    private final AiConnectionsService connections = mock(AiConnectionsService.class);
    private final FeatureBindingService service = new FeatureBindingService(bindings, providers, revisions, connections,
            mock(FeatureBindingViews.class), mock(AuditLogService.class));

    private UUID provider(AiProviderKind kind, long id) {
        AiProvider provider = new AiProvider();
        provider.setId(id);
        provider.setName("p" + id);
        provider.setKind(kind);
        UUID publicId = UUID.randomUUID();
        when(providers.findByPublicIdAndDeletedFalse(publicId)).thenReturn(Optional.of(provider));
        return publicId;
    }

    private AiFeatureBinding saved() {
        ArgumentCaptor<AiFeatureBinding> saved = ArgumentCaptor.forClass(AiFeatureBinding.class);
        verify(bindings, atLeastOnce()).save(saved.capture());
        return saved.getValue();
    }

    @Test
    void aFeatureKeepsItsOwnBackupAndBumpsTheRevision() {
        UUID gateway = provider(AiProviderKind.OPENAI_COMPATIBLE, 1);
        UUID other = provider(AiProviderKind.OPENAI_COMPATIBLE, 2);
        when(bindings.findByFeature(AiFeature.CHAT)).thenReturn(Optional.empty());

        service.bind(AiFeature.CHAT, new FeatureBindingRequest(gateway, " gpt-x ", other, " cheap "), ADMIN);

        AiFeatureBinding binding = saved();
        assertThat(binding.getProviderId()).isEqualTo(1L);
        assertThat(binding.getModel()).isEqualTo("gpt-x");
        assertThat(binding.getBackupProviderId()).isEqualTo(2L);
        assertThat(binding.getBackupModel()).isEqualTo("cheap");
        verify(revisions, atLeastOnce()).bump();
        verify(connections, atLeastOnce()).invalidate();
    }

    @Test
    void aNullBackupProviderRemovesTheBackup() {
        UUID gateway = provider(AiProviderKind.OPENAI_COMPATIBLE, 1);
        AiFeatureBinding chat = new AiFeatureBinding();
        chat.setFeature(AiFeature.CHAT);
        chat.setBackupProviderId(9L);
        chat.setBackupModel("old");
        when(bindings.findByFeature(AiFeature.CHAT)).thenReturn(Optional.of(chat));

        service.bind(AiFeature.CHAT, new FeatureBindingRequest(gateway, "m", null, null), ADMIN);

        assertThat(saved().getBackupProviderId()).isNull();
        assertThat(saved().getBackupModel()).isNull();
    }

    @Test
    void aProviderOfAKindTheFeatureDoesNotAcceptOrAMissingModelIsRefused() {
        UUID azure = provider(AiProviderKind.AZURE_SPEECH, 2);
        UUID gateway = provider(AiProviderKind.OPENAI_COMPATIBLE, 3);
        UUID kokoro = provider(AiProviderKind.KOKORO, 4);

        assertThatThrownBy(() -> service.bind(AiFeature.CHAT, new FeatureBindingRequest(azure, "m", null, null), ADMIN))
                .hasMessage("AI_PROVIDER_KIND_MISMATCH");
        assertThatThrownBy(() -> service.bind(AiFeature.SCORING_TEXT,
                new FeatureBindingRequest(gateway, null, null, null), ADMIN)).hasMessage("AI_MODEL_REQUIRED");
        // Exam speech backs up only with its own kind: Kokoro with Kokoro, exam Azure with Azure.
        assertThatThrownBy(() -> service.bind(AiFeature.SPEECH_SYNTHESIS,
                new FeatureBindingRequest(kokoro, null, gateway, "tts"), ADMIN)).hasMessage("AI_PROVIDER_KIND_MISMATCH");
        assertThatThrownBy(() -> service.bind(AiFeature.SCORING_AUDIO,
                new FeatureBindingRequest(azure, null, gateway, "m"), ADMIN)).hasMessage("AI_PROVIDER_KIND_MISMATCH");
    }

    @Test
    void practiceSpeakingIsHeardByAzureOnly() {
        UUID azure = provider(AiProviderKind.AZURE_SPEECH, 5);
        UUID backupAzure = provider(AiProviderKind.AZURE_SPEECH, 7);
        UUID gateway = provider(AiProviderKind.OPENAI_COMPATIBLE, 6);
        when(bindings.findByFeature(AiFeature.PRACTICE_SCORING_AUDIO)).thenReturn(Optional.empty());

        service.bind(AiFeature.PRACTICE_SCORING_AUDIO, new FeatureBindingRequest(azure, null, backupAzure, null), ADMIN);

        AiFeatureBinding binding = saved();
        assertThat(binding.getProviderId()).isEqualTo(5L);
        assertThat(binding.getBackupProviderId()).isEqualTo(7L);
        // Models bound here did not hear audio and answered silence with the passage.
        assertThatThrownBy(() -> service.bind(AiFeature.PRACTICE_SCORING_AUDIO,
                new FeatureBindingRequest(gateway, "audio-model", azure, null), ADMIN))
                .hasMessage("AI_PROVIDER_KIND_MISMATCH");
        assertThatThrownBy(() -> service.bind(AiFeature.PRACTICE_SCORING_AUDIO,
                new FeatureBindingRequest(azure, null, gateway, "audio-model"), ADMIN))
                .hasMessage("AI_PROVIDER_KIND_MISMATCH");
    }

    @Test
    void thePictureTakesAModelOnlyButItsBackupHasAProvider() {
        UUID gateway = provider(AiProviderKind.OPENAI_COMPATIBLE, 7);
        when(bindings.findByFeature(any())).thenReturn(Optional.empty());

        service.bind(AiFeature.GENERATION_PICTURE, new FeatureBindingRequest(null, "gpt-image-2", gateway, "combo"),
                ADMIN);

        AiFeatureBinding binding = saved();
        assertThat(binding.getProviderId()).isNull();
        assertThat(binding.getBackupProviderId()).isEqualTo(7L);
        assertThat(binding.getBackupModel()).isEqualTo("combo");
    }

    @Test
    void applyingATextBackupTouchesOnlyBoundTextFeaturesAndBumpsOnce() {
        UUID gateway = provider(AiProviderKind.OPENAI_COMPATIBLE, 8);
        AiFeatureBinding chat = new AiFeatureBinding();
        chat.setFeature(AiFeature.CHAT);
        AiFeatureBinding kokoro = new AiFeatureBinding();
        kokoro.setFeature(AiFeature.SPEECH_SYNTHESIS);
        when(bindings.findByFeature(any())).thenReturn(Optional.empty());
        when(bindings.findByFeature(AiFeature.CHAT)).thenReturn(Optional.of(chat));
        when(bindings.findByFeature(AiFeature.SPEECH_SYNTHESIS)).thenReturn(Optional.of(kokoro));

        service.applyTextBackup(new TextBackupRequest(gateway, "combo"), ADMIN);

        assertThat(chat.getBackupProviderId()).isEqualTo(8L);
        assertThat(chat.getBackupModel()).isEqualTo("combo");
        assertThat(kokoro.getBackupProviderId()).isNull();
        verify(bindings, never()).save(kokoro);
        verify(revisions, times(1)).bump();
    }

    @Test
    void pronunciationMayBeUnboundButChatMayNot() {
        AiFeatureBinding audio = new AiFeatureBinding();
        audio.setFeature(AiFeature.SCORING_AUDIO);
        when(bindings.findByFeature(AiFeature.SCORING_AUDIO)).thenReturn(Optional.of(audio));

        service.bind(AiFeature.SCORING_AUDIO, new FeatureBindingRequest(null, null, null, null), ADMIN);

        verify(bindings).delete(audio);
        assertThatThrownBy(() -> service.bind(AiFeature.CHAT, new FeatureBindingRequest(null, "m", null, null), ADMIN))
                .isInstanceOf(RuntimeException.class);
    }
}
