package com.pte.scoring.internal.vendor.azure;

import java.util.function.Function;

/**
 * Runs one answer's Azure work on a client: the bound account, or its backup account when the bound one fails for its
 * own reasons. The whole answer runs on one account, so its chunks are never scored by two.
 */
public interface AzureSpeechCalls {

    <T> T run(Function<AzureSpeechRestClient, T> work);

    /** Every answer on one fixed client (tests, and callers without a binding). */
    static AzureSpeechCalls fixed(AzureSpeechRestClient client) {
        return new AzureSpeechCalls() {
            @Override
            public <T> T run(Function<AzureSpeechRestClient, T> work) {
                return work.apply(client);
            }
        };
    }
}
