package com.pte.aiconfig.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** The single counter every save bumps, so each app instance knows when to reload its cached connections. */
@Entity
@Table(name = "ai_config_revision")
@Getter
@Setter
@NoArgsConstructor
public class AiConfigRevision {

    public static final short SINGLE_ROW_ID = 1;

    @Id
    private Short id;

    @Column(nullable = false)
    private long revision;
}
