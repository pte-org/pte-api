package com.pte.aiconfig.internal.snapshot;

/**
 * The provider (by name) and model one feature points to, and its backup. The picture feature's main connection has
 * no provider of its own (it draws with the generator's); its backup has one.
 */
public record SlotSpec(String providerName, String model, String backupProviderName, String backupModel) {

    /** A slot without a backup. */
    public SlotSpec(String providerName, String model) {
        this(providerName, model, null, null);
    }

    public SlotSpec withBackup(String provider, String backupModelName) {
        return new SlotSpec(providerName, model, provider, backupModelName);
    }
}
