package com.pte.aiconfig.internal.repository;

import com.pte.aiconfig.internal.domain.AiProvider;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AiProviderRepository extends JpaRepository<AiProvider, Long> {

    List<AiProvider> findByDeletedFalseOrderByNameAsc();

    Optional<AiProvider> findByPublicIdAndDeletedFalse(UUID publicId);

    boolean existsByNameIgnoreCaseAndDeletedFalse(String name);

    long countByDeletedFalse();
}
