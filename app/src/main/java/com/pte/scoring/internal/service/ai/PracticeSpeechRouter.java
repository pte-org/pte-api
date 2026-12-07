package com.pte.scoring.internal.service.ai;

import com.pte.scoring.internal.vendor.AiJobBudget;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.scoring.internal.vendor.AiScoreResult;
import com.pte.scoring.internal.vendor.ProviderFailures;
import com.pte.scoring.internal.vendor.SpeechConnectionScope;
import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiCallMonitor;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiConnections;
import com.pte.shared.ai.AiFeature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Runs a practice speaking answer on the Azure Speech the admin bound to {@link AiFeature#PRACTICE_SCORING_AUDIO},
 * then its backup; unbound, on the exam's {@link AiFeature#SCORING_AUDIO}. The answer is scored as in the exam: Azure
 * hears it and the practice scoring model only reads the transcript. A model never hears the recording: models bound
 * here did not hear audio and answered silence with the passage they were given.
 */
@Component
public class PracticeSpeechRouter {

    private static final Logger LOG = LoggerFactory.getLogger(PracticeSpeechRouter.class);

    private final AiConnections connections;
    private final AiCallMonitor monitor;

    public PracticeSpeechRouter(AiConnections connections, AiCallMonitor monitor) {
        this.connections = connections;
        this.monitor = monitor;
    }

    /** A router with nothing bound: Azure from the exam binding. */
    static PracticeSpeechRouter unbound() {
        return new PracticeSpeechRouter(feature -> Optional.empty(), (feature, outcome, code) -> { });
    }

    /** @param scoring the answer scored through Azure Speech and the content scorers around it */
    public AiScoreResult score(Supplier<AiScoreResult> scoring) {
        AiBinding binding = connections.resolve(AiFeature.PRACTICE_SCORING_AUDIO).orElse(null);
        if (binding == null) {
            return scoring.get();
        }
        try {
            // With a backup behind it, the main scorer runs on half the job's time so the backup still has some.
            AiScoreResult result = binding.hasBackup()
                    ? AiJobBudget.share(0.5, () -> on(binding.primary(), binding.revision(), scoring))
                    : on(binding.primary(), binding.revision(), scoring);
            monitor.record(AiFeature.PRACTICE_SCORING_AUDIO, AiCallMonitor.Outcome.OK, null);
            return result;
        } catch (AiProviderException failure) {
            if (!binding.hasBackup() || !ProviderFailures.backupWorthy(failure.getReason())) {
                monitor.record(AiFeature.PRACTICE_SCORING_AUDIO, AiCallMonitor.Outcome.FAILED,
                        ProviderFailures.reasonName(failure));
                throw failure;
            }
            LOG.warn("Practice speaking scorer failed, using the backup: provider={}, reason={}",
                    binding.primary().providerName(), ProviderFailures.reasonName(failure));
            return onBackup(binding, scoring, failure);
        }
    }

    private AiScoreResult onBackup(AiBinding binding, Supplier<AiScoreResult> scoring,
                                   AiProviderException mainFailure) {
        try {
            AiScoreResult result = on(binding.backup(), binding.revision(), scoring);
            monitor.record(AiFeature.PRACTICE_SCORING_AUDIO, AiCallMonitor.Outcome.FALLBACK_USED,
                    ProviderFailures.reasonName(mainFailure));
            return result;
        } catch (AiProviderException backupFailure) {
            monitor.record(AiFeature.PRACTICE_SCORING_AUDIO, AiCallMonitor.Outcome.FAILED,
                    ProviderFailures.reasonName(backupFailure));
            throw backupFailure;
        }
    }

    /** Pins the Azure connection for the Azure clients; the scoring model keeps its own binding. */
    private static AiScoreResult on(AiConnection connection, long revision, Supplier<AiScoreResult> scoring) {
        return SpeechConnectionScope.run(connection, revision, scoring);
    }
}
