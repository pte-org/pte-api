package com.pte.practice.internal.service;

import com.pte.practice.internal.service.mocktest.PracticeMockTestService;
import com.pte.practice.internal.service.selection.PracticeQuestionPicker;
import com.pte.practice.internal.service.timing.PracticeTimingService;

import com.pte.attempt.ResponseConfidence;
import com.pte.practice.internal.service.response.PracticeResponseFactory;
import com.pte.itembank.PracticeQuestionService;
import com.pte.practice.internal.constant.PracticeConstants;
import com.pte.practice.internal.domain.PracticeSession;
import com.pte.practice.internal.domain.PracticeResponse;
import com.pte.practice.internal.domain.enums.PracticeScoringStatus;
import com.pte.practice.internal.domain.enums.PracticeResponseStatus;
import com.pte.practice.internal.domain.enums.PracticeSessionKind;
import com.pte.practice.internal.domain.enums.PracticeSessionStatus;
import com.pte.practice.internal.dto.request.PracticeAnswerRequest;
import com.pte.practice.internal.dto.response.PracticeItemResultResponse;
import com.pte.practice.internal.exception.PracticeSessionException;
import com.pte.practice.internal.exception.PracticeSessionNotFoundException;
import com.pte.practice.internal.repository.PracticeResponseRepository;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.practice.PracticeResponseMediaValidator;
import com.pte.scoring.ScoringService;
import com.pte.reporting.SkillFormulaProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Owns the item boundary inside a practice session. The session service keeps
 * the workflow and idempotency rules; this service keeps item persistence and
 * state transitions together.
 */
@Service
public class PracticeResponseService {

    private static final Logger log = LoggerFactory.getLogger(PracticeResponseService.class);

    private final PracticeResponseRepository itemRepository;
    private final PracticeAnswerValidationService answerValidationService;
    private final PracticeResponseMediaValidator mediaValidator;
    private final PracticeScoringStateService scoringStateService;
    private final PracticeAnswerScoringRouter scoringRouter;
    private final PracticeResponseFactory responseFactory;
    private final ScoringService scoringService;
    private SkillFormulaProvider skillFormulas;

    @Autowired(required = false)
    void setSkillFormulas(SkillFormulaProvider skillFormulas) {
        this.skillFormulas = skillFormulas;
    }

    @Autowired(required = false)
    void setMockTestService(PracticeMockTestService mockTestService) {
        responseFactory.setMockTestService(mockTestService);
    }

    public PracticeResponseService(PracticeResponseRepository itemRepository,
            PracticeCatalogService catalogService, PracticeAnswerValidationService answerValidationService) {
        this(itemRepository, catalogService, answerValidationService, null, null, null, null, null, null);
    }

    /** Compatibility constructor for tests that exercise recording validation without media wiring. */
    public PracticeResponseService(PracticeResponseRepository itemRepository,
            PracticeCatalogService catalogService, PracticeAnswerValidationService answerValidationService,
            PracticeResponseMediaValidator mediaValidator) {
        this(itemRepository, catalogService, answerValidationService, mediaValidator, null, null, null, null, null);
    }

    /** Compatibility constructor for tests that predate question picking and timed sessions. */
    public PracticeResponseService(PracticeResponseRepository itemRepository,
            PracticeCatalogService catalogService, PracticeAnswerValidationService answerValidationService,
            PracticeResponseMediaValidator mediaValidator, PracticeQuestionService practiceQuestionService,
            JsonMapper jsonMapper, ScoringService scoringService, PracticeScoringStateService scoringStateService,
            PracticeScoringRequestFactory scoringRequestFactory) {
        this(itemRepository, catalogService, answerValidationService, mediaValidator, practiceQuestionService,
                jsonMapper, scoringService, scoringStateService, scoringRequestFactory, new PracticeQuestionPicker(),
                null);
    }

    @Autowired
    public PracticeResponseService(PracticeResponseRepository itemRepository,
            PracticeCatalogService catalogService, PracticeAnswerValidationService answerValidationService,
            PracticeResponseMediaValidator mediaValidator, PracticeQuestionService practiceQuestionService,
            JsonMapper jsonMapper, ScoringService scoringService, PracticeScoringStateService scoringStateService,
            PracticeScoringRequestFactory scoringRequestFactory, PracticeQuestionPicker questionPicker,
            PracticeTimingService timingService) {
        this.responseFactory = new PracticeResponseFactory(itemRepository, catalogService, practiceQuestionService,
                jsonMapper, questionPicker, timingService);
        this.itemRepository = itemRepository;
        this.answerValidationService = answerValidationService;
        this.mediaValidator = mediaValidator;
        this.scoringStateService = scoringStateService;
        this.scoringRouter = new PracticeAnswerScoringRouter(scoringService, scoringStateService,
                scoringRequestFactory);
        this.scoringService = scoringService;
    }

    public void createItemsIfNeeded(PracticeSession session) {
        responseFactory.createItemsIfNeeded(session);
    }

    public List<PracticeResponse> itemsFor(PracticeSession session) {
        if (session.getId() == null) {
            return List.of();
        }
        List<PracticeResponse> items = itemRepository
                .findByPracticeSessionIdAndDeletedFalseOrderByOrderIndexAsc(session.getId());
        return items == null ? List.of() : items;
    }

    public PracticeResponse findForUpdate(PracticeSession session, UUID itemPublicId) {
        return itemRepository.findWithLockByPublicIdAndPracticeSessionId(itemPublicId, session.getId())
                .orElseThrow(PracticeSessionNotFoundException::new);
    }

    public void requirePending(PracticeResponse item) {
        if (item.getStatus() != PracticeResponseStatus.PENDING
                && item.getStatus() != PracticeResponseStatus.SKIPPED) {
            throw notStartable();
        }
    }

    public void answer(PracticeSession session, PracticeResponse item, PracticeAnswerRequest request,
            CurrentUser caller, Instant now) {
        requirePending(item);
        answerValidationService.validate(item.getRendererKey(), item.getAnswerSchemaVersion(),
                request.payload(), request.confidence());
        validateRecordedMedia(session, item, request.payload(), caller);
        item.setSavedPayload(request.payload());
        item.setConfidence(request.confidence());
        scoringRouter.scoreOrQueue(session, item, now);
        item.setStatus(PracticeResponseStatus.ANSWERED);
        item.setAnsweredAt(now);
        item.setSkippedAt(null);
        itemRepository.saveAndFlush(item);
    }

    public void saveDraft(PracticeSession session, PracticeResponse item, String payload,
            ResponseConfidence confidence, CurrentUser caller) {
        requirePending(item);
        answerValidationService.validateDraft(item.getRendererKey(), item.getAnswerSchemaVersion(), payload, confidence);
        validateRecordedMedia(session, item, payload, caller);
        item.setSavedPayload(payload);
        item.setConfidence(confidence);
        itemRepository.saveAndFlush(item);
    }

    public void skip(PracticeResponse item, Instant now) {
        requirePending(item);
        item.setStatus(PracticeResponseStatus.SKIPPED);
        item.setSkippedAt(now);
        itemRepository.saveAndFlush(item);
    }

    public void completeIfFinished(PracticeSession session, Instant now) {
        List<PracticeResponse> items = itemsFor(session);
        if (!items.isEmpty() && items.stream().noneMatch(item -> item.getStatus() == PracticeResponseStatus.PENDING)) {
            session.setStatus(PracticeSessionStatus.COMPLETED);
            session.setCompletedAt(now);
            pinScoringVersions(session);
        }
    }

    /**
     * Pins the skill score formula and the scoring rubric in force on a session, so its answers are scored and its
     * estimate is computed with them when other versions are activated later (as an exam session keeps the rubric
     * pinned when its paper is generated). A session is pinned when it starts; completing calls it again only for a
     * session started before the pin existed. A version already pinned is kept, and one that cannot be read stays
     * empty (the session then uses the ACTIVE one) rather than stopping the student.
     */
    public void pinScoringVersions(PracticeSession session) {
        if (skillFormulas != null && session.getSkillFormulaPublicId() == null) {
            try {
                session.setSkillFormulaPublicId(skillFormulas.activeVersionPublicId());
            } catch (RuntimeException ex) {
                log.warn("No active skill score formula to pin on practice session {}", session.getPublicId());
            }
        }
        if (scoringService != null && session.getRubricVersionPublicId() == null) {
            try {
                session.setRubricVersionPublicId(scoringService.activeRubricVersionPublicId());
            } catch (RuntimeException ex) {
                log.warn("No active scoring rubric to pin on practice session {}", session.getPublicId());
            }
        }
    }

    public boolean hasProgress(PracticeSession session) {
        return itemsFor(session).stream().anyMatch(item -> item.getStatus() == PracticeResponseStatus.ANSWERED
                || (item.getSavedPayload() != null && !item.getSavedPayload().isBlank()));
    }

    private PracticeSessionException notStartable() {
        return new PracticeSessionException(HttpStatus.CONFLICT,
                PracticeConstants.PRACTICE_SESSION_NOT_STARTABLE,
                PracticeConstants.PRACTICE_SESSION_NOT_STARTABLE_MESSAGE);
    }

    private void validateRecordedMedia(PracticeSession session, PracticeResponse item,
            String payload, CurrentUser caller) {
        if (!PracticeConstants.PRACTICE_RECORDING_RENDERER_KEYS.contains(item.getRendererKey())) {
            return;
        }
        if (mediaValidator == null) {
            throw new PracticeSessionException(HttpStatus.UNPROCESSABLE_ENTITY,
                    PracticeConstants.PRACTICE_UNSUPPORTED_RUNTIME,
                    PracticeConstants.PRACTICE_UNSUPPORTED_RUNTIME_MESSAGE);
        }
        UUID mediaPublicId = answerValidationService.requireRecordedMediaPublicId(item.getRendererKey(), payload);
        mediaValidator.validatePracticeResponseAudio(mediaPublicId, session.getPublicId(), item.getPublicId(), caller);
    }

    /** Result of this item's scoring for the answer/poll response; null when scoring is not wired (unit tests). */
    public PracticeItemResultResponse resultOf(PracticeResponse item) {
        return scoringStateService == null ? null : scoringStateService.resultOf(item);
    }

    /**
     * Like {@link #resultOf(PracticeResponse)}, but a mock test (an exam rehearsal) keeps the answer key to itself
     * until the test is finished, even though its choice answers are scored on the spot.
     */
    public PracticeItemResultResponse resultOf(PracticeSession session, PracticeResponse item) {
        PracticeItemResultResponse result = resultOf(item);
        boolean rehearsing = session.effectiveKind() == PracticeSessionKind.MOCK_TEST
                && session.getStatus() != PracticeSessionStatus.COMPLETED;
        return result == null || !rehearsing ? result : result.withoutAnswerKey();
    }

    /** Repairs lost or stuck AI jobs of this session; called on every session read. */
    public void recoverScoring(PracticeSession session, Instant now) {
        if (scoringStateService == null || session.getId() == null) {
            return;
        }
        // Loaded under a lock so the recovery write sees the worker's latest state instead of a stale snapshot.
        List<PracticeResponse> scoring = itemRepository.findScoringForUpdate(session.getId());
        if (scoring != null) {
            scoring.forEach(item -> scoringStateService.recover(session, item, now));
        }
    }

    public void recoverScoring(PracticeSession session, PracticeResponse item, Instant now) {
        if (scoringStateService != null && item.getScoringStatus() == PracticeScoringStatus.SCORING) {
            scoringStateService.recover(session, item, now);
        }
    }

    /** Re-submits a FAILED item to the scorer; the caller holds the item lock. */
    public PracticeItemResultResponse retryScoring(PracticeSession session, PracticeResponse item, Instant now) {
        return scoringStateService.retry(session, item, now);
    }

}
