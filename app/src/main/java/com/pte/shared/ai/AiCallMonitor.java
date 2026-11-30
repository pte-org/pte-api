package com.pte.shared.ai;

/**
 * Where the AI clients report how their last call went, so the admin page can say "working", "switched to the
 * backup at 10:32" or "failed at 10:32: wrong key" per feature without anyone reading logs. Kept in memory only.
 */
public interface AiCallMonitor {

    enum Outcome { OK, FALLBACK_USED, FAILED }

    /** @param code a failure code (never a provider message), null for {@link Outcome#OK} */
    void record(AiFeature feature, Outcome outcome, String code);
}
