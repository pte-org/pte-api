package com.pte.tenancy;

/**
 * Approved tenants located in one province, for platform dashboards. {@code provinceCode} and
 * {@code provinceName} are both null for the single row of tenants that never gave a province.
 */
public record ProvinceTenantCount(String provinceCode, String provinceName, long count) {
}
