package com.pte.aiconfig.internal.service;

import com.pte.aiconfig.internal.domain.AiFeatureBinding;
import com.pte.aiconfig.internal.domain.AiProvider;
import com.pte.aiconfig.internal.dto.ProviderResponse;
import com.pte.aiconfig.internal.repository.AiFeatureBindingRepository;
import com.pte.aiconfig.internal.repository.AiProviderRepository;
import com.pte.shared.ai.AiFeature;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** The provider list the admin sees: never a key, only whether one is set, its last characters and who uses it. */
@Service
public class ProviderQueryService {

    private final AiProviderRepository providers;
    private final AiFeatureBindingRepository bindings;

    public ProviderQueryService(AiProviderRepository providers, AiFeatureBindingRepository bindings) {
        this.providers = providers;
        this.bindings = bindings;
    }

    @Transactional(readOnly = true)
    public List<ProviderResponse> list() {
        return providers.findByDeletedFalseOrderByNameAsc().stream().map(this::toResponse).toList();
    }

    ProviderResponse toResponse(AiProvider provider) {
        List<AiFeature> usedBy = provider.getId() == null ? List.of()
                : bindings.findUsing(provider.getId()).stream().map(AiFeatureBinding::getFeature).distinct().toList();
        return new ProviderResponse(provider.getPublicId(), provider.getName(), provider.getKind(),
                provider.getBaseUrl(), provider.getRegion(), provider.getApiKeyCiphertext() != null,
                provider.getApiKeyLast4(), usedBy);
    }
}
