package com.pte.aiconfig.internal.service;

import com.pte.aiconfig.AiConnectionsService;
import com.pte.aiconfig.internal.domain.AiFeatureBinding;
import com.pte.aiconfig.internal.domain.AiProvider;
import com.pte.aiconfig.internal.dto.FeatureBindingResponse;
import com.pte.aiconfig.internal.repository.AiFeatureBindingRepository;
import com.pte.aiconfig.internal.repository.AiProviderRepository;
import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiFeature;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * One feature as the admin page shows it: the connection in use, the backup the admin set (even when it is dropped
 * for being the same as the main one) and how the last call went on this instance.
 */
@Component
public class FeatureBindingViews {

    private static final String BACKUP_ACTIVE = "ACTIVE";
    private static final String BACKUP_SAME = "SAME_AS_MAIN";
    private static final String BACKUP_NONE = "NONE";

    private final AiFeatureBindingRepository bindings;
    private final AiProviderRepository providers;
    private final AiConnectionsService connections;
    private final InMemoryAiCallMonitor monitor;

    public FeatureBindingViews(AiFeatureBindingRepository bindings, AiProviderRepository providers,
                               AiConnectionsService connections, InMemoryAiCallMonitor monitor) {
        this.bindings = bindings;
        this.providers = providers;
        this.connections = connections;
        this.monitor = monitor;
    }

    public FeatureBindingResponse toResponse(AiFeature feature) {
        Optional<AiBinding> binding = connections.resolve(feature);
        Optional<AiProvider> backupProvider = bindings.findByFeature(feature)
                .map(AiFeatureBinding::getBackupProviderId)
                .flatMap(providers::findById)
                .filter(provider -> !provider.isDeleted());
        String backupModel = backupProvider.flatMap(provider -> bindings.findByFeature(feature))
                .map(AiFeatureBinding::getBackupModel).orElse(null);
        String backupState = backupProvider.isEmpty() ? BACKUP_NONE
                : binding.filter(AiBinding::hasBackup).isPresent() ? BACKUP_ACTIVE : BACKUP_SAME;
        InMemoryAiCallMonitor.LastCall last = monitor.last(feature);
        return new FeatureBindingResponse(feature,
                binding.map(b -> b.primary().providerId()).orElse(null),
                binding.map(b -> b.primary().providerName()).orElse(null),
                binding.map(b -> b.primary().model()).orElse(null),
                binding.map(b -> b.primary().kind()).orElse(null),
                backupState,
                backupProvider.map(AiProvider::getPublicId).orElse(null),
                backupProvider.map(AiProvider::getName).orElse(null),
                backupModel,
                last == null ? null : last.outcome().name(), last == null ? null : last.code(),
                last == null ? null : last.at());
    }
}
