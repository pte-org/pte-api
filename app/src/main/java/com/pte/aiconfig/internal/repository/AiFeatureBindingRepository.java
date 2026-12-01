package com.pte.aiconfig.internal.repository;

import com.pte.aiconfig.internal.domain.AiFeatureBinding;
import com.pte.shared.ai.AiFeature;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AiFeatureBindingRepository extends JpaRepository<AiFeatureBinding, Long> {

    Optional<AiFeatureBinding> findByFeature(AiFeature feature);

    List<AiFeatureBinding> findByProviderId(Long providerId);

    List<AiFeatureBinding> findByProviderIdOrBackupProviderId(Long providerId, Long backupProviderId);

    /** Every feature a provider serves, as its main provider or as its backup. */
    default List<AiFeatureBinding> findUsing(Long providerId) {
        return findByProviderIdOrBackupProviderId(providerId, providerId);
    }
}
