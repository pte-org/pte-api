package com.pte.aiconfig.internal.snapshot;

import com.pte.aiconfig.internal.domain.AiFeatureBinding;
import com.pte.aiconfig.internal.domain.AiProvider;
import com.pte.aiconfig.internal.repository.AiFeatureBindingRepository;
import com.pte.aiconfig.internal.repository.AiProviderRepository;
import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiFeature;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Builds every feature's binding from the database, or from the environment while nothing is stored there. */
@Component
public class SnapshotLoader {

    private final AiProviderRepository providers;
    private final AiFeatureBindingRepository bindings;
    private final EnvAiDefaults defaults;
    private final ProviderKeyCodec keys;

    public SnapshotLoader(AiProviderRepository providers, AiFeatureBindingRepository bindings, EnvAiDefaults defaults,
                          ProviderKeyCodec keys) {
        this.providers = providers;
        this.bindings = bindings;
        this.defaults = defaults;
        this.keys = keys;
    }

    @Transactional(readOnly = true)
    public Map<AiFeature, AiBinding> load(long revision) {
        if (!keys.canSeal() || providers.countByDeletedFalse() == 0) {
            return BindingAssembler.assemble(defaults.providers(), defaults.slots(), revision);
        }
        Map<String, ProviderSpec> specs = new LinkedHashMap<>();
        Map<Long, String> namesById = new HashMap<>();
        for (AiProvider provider : providers.findByDeletedFalseOrderByNameAsc()) {
            specs.put(provider.getName(), new ProviderSpec(provider.getPublicId(), provider.getName(), provider.getKind(),
                    provider.getBaseUrl(), provider.getRegion(), keys.open(provider)));
            namesById.put(provider.getId(), provider.getName());
        }
        Map<AiFeature, SlotSpec> slots = new EnumMap<>(AiFeature.class);
        for (AiFeatureBinding binding : bindings.findAll()) {
            String providerName = binding.getProviderId() == null ? null : namesById.get(binding.getProviderId());
            String backupName = binding.getBackupProviderId() == null ? null
                    : namesById.get(binding.getBackupProviderId());
            slots.put(binding.getFeature(),
                    new SlotSpec(providerName, binding.getModel(), backupName, binding.getBackupModel()));
        }
        return BindingAssembler.assemble(specs, slots, revision);
    }
}
