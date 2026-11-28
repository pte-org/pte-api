package com.pte.practice.internal.service.session.expiry;

import com.pte.practice.internal.repository.PracticeSessionRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;

/**
 * Scheduled sweep that marks practice sessions as EXPIRED when their deadline passes.
 * Runs periodically to enforce the deadline hard limit on session mutations.
 */
@Component
public class PracticeSessionExpirySweeper {

    private final PracticeSessionRepository sessionRepository;
    private final Clock clock;

    public PracticeSessionExpirySweeper(PracticeSessionRepository sessionRepository, Clock clock) {
        this.sessionRepository = sessionRepository;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${practice.session.expiry.sweep-delay-ms:60000}")
    public int sweep() {
        return sessionRepository.expireOverdue(clock.instant());
    }
}
