package com.pte.scoring.internal.vendor;

import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiProviderKind;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Pins practice speaking to one connection while it is scored. The practice speaking router tries the main
 * connection, then the backup, which may be of another kind (Azure or a model that hears audio); the clients below it
 * read the pinned connection of their own kind instead of their usual binding, and leave the fallback and its report
 * to the router.
 */
public final class SpeechConnectionScope {

    /** The connection to use and the binding revision it came from, so clients built from it can be cached. */
    public record Pinned(AiConnection connection, long revision) {
    }

    private static final ThreadLocal<Pinned> CURRENT = new ThreadLocal<>();

    private SpeechConnectionScope() {
    }

    /** Runs {@code work} on {@code connection}, restoring what was pinned before. */
    public static <T> T run(AiConnection connection, long revision, Supplier<T> work) {
        Pinned previous = CURRENT.get();
        CURRENT.set(new Pinned(connection, revision));
        try {
            return work.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    /** The pinned connection when it is of {@code kind}; empty otherwise, so the client uses its own binding. */
    public static Optional<Pinned> pinned(AiProviderKind kind) {
        Pinned pinned = CURRENT.get();
        return pinned != null && pinned.connection().kind() == kind ? Optional.of(pinned) : Optional.empty();
    }
}
