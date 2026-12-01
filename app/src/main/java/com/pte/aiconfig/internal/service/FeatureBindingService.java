package com.pte.aiconfig.internal.service;

import com.pte.aiconfig.AiConnectionsService;
import com.pte.aiconfig.internal.constant.AiConfigConstants;
import com.pte.aiconfig.internal.domain.AiFeatureBinding;
import com.pte.aiconfig.internal.domain.AiProvider;
import com.pte.aiconfig.internal.dto.FeatureBindingRequest;
import com.pte.aiconfig.internal.dto.FeatureBindingResponse;
import com.pte.aiconfig.internal.dto.TextBackupRequest;
import com.pte.aiconfig.internal.exception.AiConfigException;
import com.pte.aiconfig.internal.repository.AiConfigRevisionRepository;
import com.pte.aiconfig.internal.repository.AiFeatureBindingRepository;
import com.pte.aiconfig.internal.repository.AiProviderRepository;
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
import java.util.UUID;

/**
 * Which provider and model each feature uses, and its own backup. Changing a model needs no password: the key and
 * address do not move. The picture feature's main model draws with the generator's provider; its backup names one.
 */
@Service
public class FeatureBindingService {

    private static final String ARROW = " -> ";
    private static final String NONE = "-";
    private static final Set<AiFeature> OPTIONAL = EnumSet.of(AiFeature.SCORING_AUDIO, AiFeature.SPEECH_SYNTHESIS,
            AiFeature.PRACTICE_SCORING_TEXT, AiFeature.PRACTICE_SCORING_AUDIO);

    private final AiFeatureBindingRepository bindings;
    private final AiProviderRepository providers;
    private final AiConfigRevisionRepository revisions;
    private final AiConnectionsService connections;
    private final FeatureBindingViews views;
    private final AuditLogService audit;

    public FeatureBindingService(AiFeatureBindingRepository bindings, AiProviderRepository providers,
                                 AiConfigRevisionRepository revisions, AiConnectionsService connections,
                                 FeatureBindingViews views, AuditLogService audit) {
        this.bindings = bindings;
        this.providers = providers;
        this.revisions = revisions;
        this.connections = connections;
        this.views = views;
        this.audit = audit;
    }

    public List<FeatureBindingResponse> list() {
        return Arrays.stream(AiFeature.values()).map(views::toResponse).toList();
    }

    /** Sets the feature's main provider and model and its backup; a null backup provider removes the backup. */
    @Transactional
    public FeatureBindingResponse bind(AiFeature feature, FeatureBindingRequest request, CurrentUser caller) {
        Optional<AiFeatureBinding> stored = bindings.findByFeature(feature);
        if (feature != AiFeature.GENERATION_PICTURE && request.providerId() == null) {
            unbindOptional(feature, stored, caller);
            return views.toResponse(feature);
        }
        AiFeatureBinding binding = stored.orElseGet(() -> newBinding(feature));
        String before = describe(binding);
        if (feature == AiFeature.GENERATION_PICTURE) {
            binding.setProviderId(null);
            binding.setModel(requireModel(request.model()));
        } else {
            AiProvider main = requireAccepted(request.providerId(), feature);
            binding.setProviderId(main.getId());
            binding.setModel(modelFor(main.getKind(), request.model()));
        }
        setBackup(binding, feature, request.backupProviderId(), request.backupModel());
        bindings.save(binding);
        recordChange(caller, feature, before + ARROW + describe(binding));
        bumpRevision();
        return views.toResponse(feature);
    }

    /** One backup for every bound text feature, in one save and one revision. */
    @Transactional
    public List<FeatureBindingResponse> applyTextBackup(TextBackupRequest request, CurrentUser caller) {
        AiProvider provider = requireAccepted(request.providerId(), AiFeature.CHAT);
        String model = requireModel(request.model());
        for (AiFeature feature : AiFeature.values()) {
            if (!feature.isText()) {
                continue;
            }
            bindings.findByFeature(feature).ifPresent(binding -> {
                String before = describe(binding);
                binding.setBackupProviderId(provider.getId());
                binding.setBackupModel(model);
                bindings.save(binding);
                recordChange(caller, feature, before + ARROW + describe(binding));
            });
        }
        bumpRevision();
        return list();
    }

    /**
     * Pronunciation, reading aloud and the practice slots may be left without a provider (an empty practice slot means
     * practice follows the exam configuration); the other features always need one. Without a main provider the
     * backup goes too.
     */
    private void unbindOptional(AiFeature feature, Optional<AiFeatureBinding> stored, CurrentUser caller) {
        if (!OPTIONAL.contains(feature)) {
            throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_PROVIDER_NOT_FOUND);
        }
        stored.ifPresent(binding -> {
            String before = describe(binding);
            bindings.delete(binding);
            recordChange(caller, feature, before + ARROW + NONE);
            bumpRevision();
        });
    }

    private void setBackup(AiFeatureBinding binding, AiFeature feature, UUID providerId, String model) {
        if (providerId == null) {
            binding.setBackupProviderId(null);
            binding.setBackupModel(null);
            return;
        }
        AiProvider backup = requireAccepted(providerId, feature);
        binding.setBackupProviderId(backup.getId());
        binding.setBackupModel(modelFor(backup.getKind(), model));
    }

    private static AiFeatureBinding newBinding(AiFeature feature) {
        AiFeatureBinding created = new AiFeatureBinding();
        created.setFeature(feature);
        return created;
    }

    private static String modelFor(AiProviderKind kind, String model) {
        return kind == AiProviderKind.OPENAI_COMPATIBLE ? requireModel(model) : null;
    }

    private static String requireModel(String model) {
        if (model == null || model.isBlank()) {
            throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_MODEL_REQUIRED);
        }
        return model.strip();
    }

    private AiProvider requireAccepted(UUID providerId, AiFeature feature) {
        AiProvider provider = providers.findByPublicIdAndDeletedFalse(providerId)
                .orElseThrow(() -> new AiConfigException(HttpStatus.NOT_FOUND, AiConfigConstants.AI_PROVIDER_NOT_FOUND));
        if (!feature.accepts(provider.getKind())) {
            throw new AiConfigException(HttpStatus.BAD_REQUEST, AiConfigConstants.AI_PROVIDER_KIND_MISMATCH);
        }
        return provider;
    }

    private void recordChange(CurrentUser caller, AiFeature feature, String summary) {
        audit.record(caller, AiConfigConstants.AUDIT_AGGREGATE_BINDING, feature.name(), AiConfigConstants.AUDIT_UPDATED,
                feature.name() + ": " + summary);
    }

    private void bumpRevision() {
        revisions.bump();
        connections.invalidate();
    }

    private String describe(AiFeatureBinding binding) {
        return nameOf(binding.getProviderId()) + "/" + orNone(binding.getModel()) + " backup "
                + nameOf(binding.getBackupProviderId()) + "/" + orNone(binding.getBackupModel());
    }

    private String nameOf(Long providerId) {
        return providerId == null ? NONE : providers.findById(providerId).map(AiProvider::getName).orElse(NONE);
    }

    private static String orNone(String value) {
        return value == null ? NONE : value;
    }
}
