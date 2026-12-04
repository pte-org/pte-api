package com.pte.attempt.internal.service;

import com.pte.attempt.domain.ExamAttempt;
import com.pte.attempt.domain.enums.AttemptStatus;
import com.pte.attempt.internal.dto.response.DemoAnswerResponse;
import com.pte.attempt.internal.exception.AttemptAlreadyCompleteException;
import com.pte.attempt.internal.exception.AttemptNotFoundException;
import com.pte.attempt.internal.mapper.DemoAnswerPayloadBuilder;
import com.pte.attempt.internal.repository.ExamAttemptRepository;
import com.pte.session.SessionService;
import com.pte.shared.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

/**
 * Demo auto-fill: hands a candidate the sample answer of an item in their own running attempt.
 * Deliberately always on, so a demo can run against a deployed server without any toggle.
 */
@Service
public class AttemptDemoAnswerService {

    private final AttemptAccess access;
    private final ExamContentService contentService;
    private final DemoAnswerPayloadBuilder payloadBuilder;

    public AttemptDemoAnswerService(ExamAttemptRepository attemptRepository, SessionService sessionService,
            Clock clock, ExamContentService contentService, DemoAnswerPayloadBuilder payloadBuilder) {
        this.access = new AttemptAccess(attemptRepository, sessionService, clock);
        this.contentService = contentService;
        this.payloadBuilder = payloadBuilder;
    }

    @Transactional(readOnly = true)
    public DemoAnswerResponse demoAnswer(UUID attemptPublicId, UUID itemPublicId, CurrentUser caller) {
        ExamAttempt attempt = access.findOwned(attemptPublicId, caller);
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            throw new AttemptAlreadyCompleteException();
        }
        return contentService.item(attempt, itemPublicId)
                .map(item -> new DemoAnswerResponse(payloadBuilder.build(item)))
                .orElseThrow(AttemptNotFoundException::new);
    }
}
