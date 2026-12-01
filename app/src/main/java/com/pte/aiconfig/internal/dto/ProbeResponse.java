package com.pte.aiconfig.internal.dto;

/** A connection test: ok with its latency and the model that answered, or a failure code (never a provider message). */
public record ProbeResponse(boolean ok, long latencyMs, String failureCode, String servedModel) {
}
