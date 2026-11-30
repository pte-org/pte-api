package com.pte.aiconfig.internal.snapshot;

/** The provider (by name) and model one feature slot points to; the picture slot has no provider of its own. */
public record SlotSpec(String providerName, String model) {
}
