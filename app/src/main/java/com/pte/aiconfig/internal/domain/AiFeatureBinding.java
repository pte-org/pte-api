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

/** Which provider and model one feature slot uses. {@code providerId} is null for the picture slot. */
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

    @Version
    @Column(nullable = false)
    private long version;
}
