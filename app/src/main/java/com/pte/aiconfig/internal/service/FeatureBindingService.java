package com.pte.aiconfig.internal.service;

import com.pte.aiconfig.AiConnectionsService;
import com.pte.aiconfig.internal.constant.AiConfigConstants;
import com.pte.aiconfig.internal.domain.AiFeatureBinding;
import com.pte.aiconfig.internal.domain.AiProvider;
import com.pte.aiconfig.internal.dto.BackupRequest;
import com.pte.aiconfig.internal.dto.FeatureBindingRequest;
import com.pte.aiconfig.internal.dto.FeatureBindingResponse;
import com.pte.aiconfig.internal.exception.AiConfigException;
import com.pte.aiconfig.internal.repository.AiConfigRevisionRepository;
import com.pte.aiconfig.internal.repository.AiFeatureBindingRepository;
import com.pte.aiconfig.internal.repository.AiProviderRepository;
import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Which provider and model each feature uses, and the shared backup. Changing a model needs no password: the key and
 * address do not move. The picture slot takes a model only and draws with the generator's provider.
 */
@Service
public class FeatureBindingService {

    private static final String BACKUP_ACTIVE = "ACTIVE";
    private static final String BACKUP_SAME = "SAME_AS_MAIN";
    private static final String BACKUP_NONE = "NONE";
    private static final String ARROW = " -> ";
    private static final Set<AiFeature> OPTIONAL = EnumSet.of(AiFeature.SCORING_AUDIO, AiFeature.SPEECH_SYNTHESIS,
            AiFeature.PRACTICE_SCORING_TEXT);

    private final AiFeatureBindingRepository bindings;
    private final AiProviderRepository providers;
    private final AiConfigRevisionRepository revisions;
    private final AiConnectionsService connections;
    private final InMemoryAiCallMonitor monitor;
    private final AuditLogService audit;

    public FeatureBindingService(AiFeatureBindingRepository bindings, AiProviderRepository providers,
                                 AiConfigRevisionRepository revisions, AiConnectionsService connections,
                                 InMemoryAiCallMonitor monitor, AuditLogService audit) {
        this.bindings = bindings;
        this.providers = providers;
        this.revisions = revisions;
        this.connections = connections;
        this.monitor = monitor;
        this.audit = audit;
    }

    public List<FeatureBindingResponse> list() {
        return Arrays.stream(AiFeature.values()).map(this::toResponse).toList();
    }

    @Transactional
    public FeatureBindingResponse bind(AiFeature feature, FeatureBindingRequest request, CurrentUser caller) {
        if (feature.backupSlot() == null && feature.requiredKind() == AiProviderKind.OPENAI_COMPATIBLE) {
            throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_FEATURE_NOT_BINDABLE);
        }
        Long providerId = null;
        if (feature != AiFeature.GENERATION_PICTURE) {
            if (request.providerId() == null) {
                unbindOptional(feature, caller);
                return toResponse(feature);
            }
            providerId = requireKind(request.providerId(), feature.requiredKind()).getId();
        }
        save(feature, providerId, modelFor(feature, request.model()), caller);
        return toResponse(feature);
    }

    @Transactional
    public List<FeatureBindingResponse> bindBackup(BackupRequest request, CurrentUser caller) {
        Long providerId = requireKind(request.providerId(), AiProviderKind.OPENAI_COMPATIBLE).getId();
        save(AiFeature.BACKUP_TEXT, providerId, requireModel(request.textModel()), caller);
        if (request.pictureModel() == null || request.pictureModel().isBlank()) {
            bindings.findByFeature(AiFeature.BACKUP_PICTURE).ifPresent(bindings::delete);
        } else {
            save(AiFeature.BACKUP_PICTURE, providerId, request.pictureModel().strip(), caller);
        }
        return list();
    }

    /**
     * Pronunciation, reading aloud and the practice scoring slot may be left without a provider (an empty practice slot
     * means practice uses the exam configuration); the other features always need one.
     */
    private void unbindOptional(AiFeature feature, CurrentUser caller) {
        if (!OPTIONAL.contains(feature)) {
            throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_PROVIDER_NOT_FOUND);
        }
        bindings.findByFeature(feature).ifPresent(binding -> {
            bindings.delete(binding);
            changed(caller, feature, describe(binding) + ARROW + "-");
        });
    }

    private void save(AiFeature feature, Long providerId, String model, CurrentUser caller) {
        AiFeatureBinding binding = bindings.findByFeature(feature).orElseGet(() -> {
            AiFeatureBinding created = new AiFeatureBinding();
            created.setFeature(feature);
            return created;
        });
        String before = describe(binding);
        binding.setProviderId(providerId);
        binding.setModel(model);
        bindings.save(binding);
        changed(caller, feature, before + ARROW + describe(binding));
    }

    private String modelFor(AiFeature feature, String model) {
        return feature.requiredKind() == AiProviderKind.OPENAI_COMPATIBLE ? requireModel(model) : null;
    }

    private static String requireModel(String model) {
        if (model == null || model.isBlank()) {
            throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_MODEL_REQUIRED);
        }
        return model.strip();
    }

    private AiProvider requireKind(java.util.UUID providerId, AiProviderKind kind) {
        AiProvider provider = providers.findByPublicIdAndDeletedFalse(providerId)
                .orElseThrow(() -> new AiConfigException(HttpStatus.NOT_FOUND, AiConfigConstants.AI_PROVIDER_NOT_FOUND));
        if (provider.getKind() != kind) {
            throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_PROVIDER_KIND_MISMATCH);
        }
        return provider;
    }

    private void changed(CurrentUser caller, AiFeature feature, String summary) {
        revisions.bump();
        connections.invalidate();
        audit.record(caller, AiConfigConstants.AUDIT_AGGREGATE_BINDING, feature.name(), AiConfigConstants.AUDIT_UPDATED,
                feature.name() + ": " + summary);
    }

    private String describe(AiFeatureBinding binding) {
        String provider = binding.getProviderId() == null ? "-" : providers.findById(binding.getProviderId())
                .map(AiProvider::getName).orElse("-");
        return provider + "/" + (binding.getModel() == null ? "-" : binding.getModel());
    }

    private FeatureBindingResponse toResponse(AiFeature feature) {
        Optional<AiBinding> binding = connections.resolve(feature);
        InMemoryAiCallMonitor.LastCall last = monitor.last(feature);
        String backupState = feature.backupSlot() == null ? BACKUP_NONE
                : binding.map(b -> b.hasBackup() ? BACKUP_ACTIVE : BACKUP_SAME).orElse(BACKUP_NONE);
        if (BACKUP_SAME.equals(backupState) && connections.resolve(feature.backupSlot()).isEmpty()) {
            backupState = BACKUP_NONE;
        }
        return new FeatureBindingResponse(feature,
                binding.map(b -> b.primary().providerId()).orElse(null),
                binding.map(b -> b.primary().providerName()).orElse(null),
                binding.map(b -> b.primary().model()).orElse(null), backupState,
                binding.filter(AiBinding::hasBackup).map(b -> b.backup().providerName()).orElse(null),
                binding.filter(AiBinding::hasBackup).map(b -> b.backup().model()).orElse(null),
                last == null ? null : last.outcome().name(), last == null ? null : last.code(),
                last == null ? null : last.at());
    }
}
