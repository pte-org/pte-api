package com.pte.scoring.internal.service.ai;

import com.pte.scoring.domain.enums.AiFailureReason;
import com.pte.scoring.internal.vendor.AiProviderException;
import com.pte.scoring.internal.vendor.AiScoreResult;
import com.pte.scoring.internal.vendor.ProviderFailures;
import com.pte.scoring.internal.vendor.SpeechConnectionScope;
import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiCallMonitor;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiConnections;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Who hears a practice speaking answer: what the admin bound to {@link AiFeature#PRACTICE_SCORING_AUDIO} (Azure
 * Speech, or a model that hears audio), then its backup, which may be the other kind. Unbound, the practice scoring
 * model hears it. The exam never comes here: exam pronunciation stays on Azure.
 */
@Component
public class PracticeSpeechRouter {

    private static final Logger LOG = LoggerFactory.getLogger(PracticeSpeechRouter.class);
    private static final String NO_AUDIO_MODEL = "No model scorer hears this task type";

    private final AiConnections connections;
    private final AiCallMonitor monitor;

    public PracticeSpeechRouter(AiConnections connections, AiCallMonitor monitor) {
        this.connections = connections;
        this.monitor = monitor;
    }

    /** A router with nothing bound: the practice scoring model hears every answer it can. */
    static PracticeSpeechRouter unbound() {
        return new PracticeSpeechRouter(feature -> Optional.empty(), (feature, outcome, code) -> { });
    }

    /**
     * @param byModel the answer heard by a model; null when no model scorer hears this task type
     * @param byAzure the answer scored through Azure Speech (and the content scorers around it)
     */
    public AiScoreResult score(Supplier<AiScoreResult> byModel, Supplier<AiScoreResult> byAzure) {
        AiBinding binding = connections.resolve(AiFeature.PRACTICE_SCORING_AUDIO).orElse(null);
        if (binding == null) {
            return byModel != null ? byModel.get() : byAzure.get();
        }
        try {
            AiScoreResult result = on(binding.primary(), binding.revision(), byModel, byAzure);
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
            return onBackup(binding, byModel, byAzure, failure);
        }
    }

    private AiScoreResult onBackup(AiBinding binding, Supplier<AiScoreResult> byModel, Supplier<AiScoreResult> byAzure,
                                   AiProviderException mainFailure) {
        try {
            AiScoreResult result = on(binding.backup(), binding.revision(), byModel, byAzure);
            monitor.record(AiFeature.PRACTICE_SCORING_AUDIO, AiCallMonitor.Outcome.FALLBACK_USED,
                    ProviderFailures.reasonName(mainFailure));
            return result;
        } catch (AiProviderException backupFailure) {
            monitor.record(AiFeature.PRACTICE_SCORING_AUDIO, AiCallMonitor.Outcome.FAILED,
                    ProviderFailures.reasonName(backupFailure));
            throw backupFailure;
        }
    }

    private static AiScoreResult on(AiConnection connection, long revision, Supplier<AiScoreResult> byModel,
                                    Supplier<AiScoreResult> byAzure) {
        if (connection.kind() == AiProviderKind.AZURE_SPEECH) {
            return SpeechConnectionScope.run(connection, revision, byAzure);
        }
        if (byModel == null) {
            throw new AiProviderException(AiFailureReason.PROVIDER_UNAVAILABLE, NO_AUDIO_MODEL);
        }
        return SpeechConnectionScope.run(connection, revision, byModel);
    }
}
