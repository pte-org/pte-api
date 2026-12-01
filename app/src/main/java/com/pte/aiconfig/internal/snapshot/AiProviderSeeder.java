package com.pte.aiconfig.internal.snapshot;

import com.pte.aiconfig.internal.domain.AiFeatureBinding;
import com.pte.aiconfig.internal.domain.AiProvider;
import com.pte.aiconfig.internal.repository.AiConfigRevisionRepository;
import com.pte.aiconfig.internal.repository.AiFeatureBindingRepository;
import com.pte.aiconfig.internal.repository.AiProviderRepository;
import com.pte.shared.ai.AiFeature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;

/**
 * Imports the environment's providers and models once, the first time the app starts with a master key and an empty
 * provider table. From then on the database wins and the env values are only read again if the table is emptied.
 */
@Component
public class AiProviderSeeder {

    private static final Logger LOG = LoggerFactory.getLogger(AiProviderSeeder.class);

    private final EnvAiDefaults defaults;
    private final AiProviderRepository providers;
    private final AiFeatureBindingRepository bindings;
    private final AiConfigRevisionRepository revisions;
    private final ProviderKeyCodec keys;

    public AiProviderSeeder(EnvAiDefaults defaults, AiProviderRepository providers, AiFeatureBindingRepository bindings,
                            AiConfigRevisionRepository revisions, ProviderKeyCodec keys) {
        this.defaults = defaults;
        this.providers = providers;
        this.bindings = bindings;
        this.revisions = revisions;
        this.keys = keys;
    }

    /** @return whether anything was imported */
    @Transactional
    public boolean seedIfEmpty() {
        if (!keys.canSeal() || providers.countByDeletedFalse() > 0) {
            return false;
        }
        Map<String, Long> idsByName = new HashMap<>();
        for (ProviderSpec spec : defaults.providers().values()) {
            AiProvider provider = new AiProvider();
            provider.setName(spec.name());
            provider.setKind(spec.kind());
            provider.setBaseUrl(spec.baseUrl());
            provider.setRegion(spec.region());
            keys.store(provider, spec.apiKey());
            idsByName.put(spec.name(), providers.save(provider).getId());
        }
        for (Map.Entry<AiFeature, SlotSpec> slot : defaults.slots().entrySet()) {
            Long providerId = slot.getValue().providerName() == null ? null
                    : idsByName.get(slot.getValue().providerName());
            if (slot.getKey() != AiFeature.GENERATION_PICTURE && providerId == null) {
                continue;
            }
            AiFeatureBinding binding = new AiFeatureBinding();
            binding.setFeature(slot.getKey());
            binding.setProviderId(providerId);
            binding.setModel(slot.getValue().model());
            String backupName = slot.getValue().backupProviderName();
            binding.setBackupProviderId(backupName == null ? null : idsByName.get(backupName));
            binding.setBackupModel(binding.getBackupProviderId() == null ? null : slot.getValue().backupModel());
            bindings.save(binding);
        }
        revisions.bump();
        LOG.info("AI providers imported from the environment: providers={}", idsByName.keySet());
        return true;
    }
}
