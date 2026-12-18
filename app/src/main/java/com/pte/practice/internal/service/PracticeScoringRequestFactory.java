package com.pte.practice.internal.service;

import com.pte.practice.internal.domain.PracticeResponse;
import com.pte.practice.internal.domain.PracticeSession;
import com.pte.practice.internal.repository.PracticeSessionRepository;
import com.pte.scoring.PracticeScoringException;
import com.pte.scoring.PracticeScoringFailure;
import com.pte.scoring.PracticeScoringRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Builds the exam-shaped scoring request from the content a practice item pinned when its session started, so a
 * later edit to the question never changes how an answer is scored. The request also carries the rubric version the
 * session pinned, so an answer scored or retried after a new rubric is activated keeps its session's rubric. Shared
 * by the async worker and the inline objective path.
 */
@Component
public class PracticeScoringRequestFactory {

    private final PracticeAnswerCanonicalizer canonicalizer;
    private final PracticeSessionRepository sessionRepository;

    /** Without sessions to read pins from: every request is scored with the ACTIVE rubric. */
    public PracticeScoringRequestFactory(PracticeAnswerCanonicalizer canonicalizer) {
        this(canonicalizer, null);
    }

    @Autowired
    public PracticeScoringRequestFactory(PracticeAnswerCanonicalizer canonicalizer,
            PracticeSessionRepository sessionRepository) {
        this.canonicalizer = canonicalizer;
        this.sessionRepository = sessionRepository;
    }

    /** @throws PracticeScoringException INVALID_PAYLOAD when the saved answer has no scoreable form */
    public PracticeScoringRequest build(PracticeResponse item, UUID tenantId) {
        String payload = canonicalizer.canonicalize(item.getRendererKey(), item.getSavedPayload(),
                item.getObjectiveOptionsJson(), item.getOptionsJson()).orElseThrow(
                        () -> new PracticeScoringException(PracticeScoringFailure.INVALID_PAYLOAD));
        return new PracticeScoringRequest(item.getTaskCode(), payload, item.getPromptText(),
                item.getReferenceAnswerText(), item.getCorrectAnswerText(), item.getImagePromptRef(),
                item.getMinWordCount(), item.getMaxWordCount(), item.getObjectiveOptionsJson(), tenantId,
                item.getFeedbackLanguage(), pinnedRubricOf(item));
    }

    /** The rubric the item's session pinned; null (the ACTIVE one) when it has none or cannot be read. */
    private UUID pinnedRubricOf(PracticeResponse item) {
        if (sessionRepository == null || item.getPracticeSessionId() == null) {
            return null;
        }
        return sessionRepository.findById(item.getPracticeSessionId())
                .map(PracticeSession::getRubricVersionPublicId).orElse(null);
    }
}
