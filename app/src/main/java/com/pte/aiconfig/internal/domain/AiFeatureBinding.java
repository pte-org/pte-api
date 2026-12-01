package com.pte.aiconfig.internal.domain;

import com.pte.shared.ai.AiFeature;
import com.pte.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Which provider and model one feature uses, and its own backup. {@code providerId} is null for the picture feature,
 * whose main model draws with the generator's provider; its backup names a provider of its own.
 */
@Entity
@Table(name = "ai_feature_bindings")
@Getter
@Setter
@NoArgsConstructor
public class AiFeatureBinding extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, unique = true, length = 40)
    private AiFeature feature;

    private Long providerId;

    @Column(length = 100)
    private String model;

    private Long backupProviderId;

    @Column(length = 100)
    private String backupModel;

    @Version
    @Column(nullable = false)
    private long version;
}
