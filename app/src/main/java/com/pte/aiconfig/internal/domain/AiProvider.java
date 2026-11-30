package com.pte.aiconfig.internal.domain;

import com.pte.shared.ai.AiProviderKind;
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

/** A service the AI features can call. The key is kept only as ciphertext plus its last four characters. */
@Entity
@Table(name = "ai_providers")
@Getter
@Setter
@NoArgsConstructor
public class AiProvider extends BaseEntity {

    @Column(nullable = false, length = 80)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AiProviderKind kind;

    @Column(length = 300)
    private String baseUrl;

    @Column(length = 40)
    private String region;

    @Column(columnDefinition = "text")
    private String apiKeyCiphertext;

    @Column(name = "api_key_last4", length = 4)
    private String apiKeyLast4;

    @Version
    @Column(nullable = false)
    private long version;
}
