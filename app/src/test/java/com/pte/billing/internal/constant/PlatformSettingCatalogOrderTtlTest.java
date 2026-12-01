package com.pte.billing.internal.constant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** FR-13: the order TTL is a catalogued, editable platform setting in minutes, default 1440 (24 hours). */
class PlatformSettingCatalogOrderTtlTest {

    @Test
    void theOrderTtlSettingIsCataloguedInMinutesWithA24HourDefault() {
        PlatformSettingCatalog.Definition definition = PlatformSettingCatalog.find("order_pending_ttl_minutes");

        assertThat(definition).as("order_pending_ttl_minutes must be in the catalog").isNotNull();
        assertThat(definition.defaultValue()).isEqualTo("1440");
        assertThat(definition.unit()).isEqualTo("minutes");
        assertThat(definition.editable()).isTrue();
        assertThat(definition.minimum()).isNotNull().isGreaterThanOrEqualTo(1);
    }
}
