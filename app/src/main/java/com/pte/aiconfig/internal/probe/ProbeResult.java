package com.pte.aiconfig.internal.probe;

/** The outcome of a connection test: ok with the model that answered, or one failure code. */
public record ProbeResult(boolean ok, long latencyMs, String failureCode, String servedModel) {

    public static ProbeResult ok(long latencyMs, String servedModel) {
        return new ProbeResult(true, latencyMs, null, servedModel);
    }

    public static ProbeResult failed(long latencyMs, String failureCode) {
        return new ProbeResult(false, latencyMs, failureCode, null);
    }
}
