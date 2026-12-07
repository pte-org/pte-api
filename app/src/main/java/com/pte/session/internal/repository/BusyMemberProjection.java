package com.pte.session.internal.repository;

import java.time.Instant;
import java.util.UUID;

/** A student or proctor already taken by another exam in a time window, and the exam that takes them. */
public interface BusyMemberProjection {
    UUID getMemberPublicId();

    UUID getSessionPublicId();

    String getSessionName();

    Instant getOpensAt();

    Instant getClosesAt();
}
