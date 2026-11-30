package com.pte.aiconfig;

import com.pte.aiconfig.internal.constant.AiConfigConstants;
import com.pte.aiconfig.internal.repository.AiConfigRevisionRepository;
import com.pte.aiconfig.internal.snapshot.AiProviderSeeder;
import com.pte.aiconfig.internal.snapshot.SnapshotLoader;
import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiConnections;
import com.pte.shared.ai.AiFeature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.Map;
import java.util.Optional;

/**
 * The connections every AI feature uses, cached in memory. The cache is rebuilt when the stored revision moves, which
 * every save does; the revision is read at most once a second, so a change made on another instance shows up there too.
 * A failed read keeps the last good snapshot: a database hiccup must not cut every AI feature off.
 */
@Service
public class AiConnectionsService implements AiConnections {

    private static final Logger LOG = LoggerFactory.getLogger(AiConnectionsService.class);

    private record Snapshot(long revision, Map<AiFeature, AiBinding> bindings, long checkedAtMillis) {
    }

    private final SnapshotLoader loader;
    private final AiConfigRevisionRepository revisions;
    private final AiProviderSeeder seeder;
    private final Clock clock;
    private volatile Snapshot snapshot;

    public AiConnectionsService(SnapshotLoader loader, AiConfigRevisionRepository revisions, AiProviderSeeder seeder,
                                Clock clock) {
        this.loader = loader;
        this.revisions = revisions;
        this.seeder = seeder;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void seedOnStartup() {
        try {
            seeder.seedIfEmpty();
        } catch (RuntimeException ex) {
            LOG.warn("AI providers could not be imported from the environment ({}); the env values stay in use",
                    ex.getClass().getSimpleName());
        }
    }

    @Override
    public Optional<AiBinding> resolve(AiFeature feature) {
        return Optional.ofNullable(current().bindings().get(feature));
    }

    /** Forces the next {@link #resolve} to check the revision: called after a save on this instance. */
    public void invalidate() {
        Snapshot last = snapshot;
        if (last != null) {
            snapshot = new Snapshot(last.revision(), last.bindings(), 0L);
        }
    }

    private Snapshot current() {
        Snapshot last = snapshot;
        long now = clock.millis();
        if (last != null && now - last.checkedAtMillis() < AiConfigConstants.REVISION_CHECK_MILLIS) {
            return last;
        }
        synchronized (this) {
            last = snapshot;
            if (last != null && now - last.checkedAtMillis() < AiConfigConstants.REVISION_CHECK_MILLIS) {
                return last;
            }
            snapshot = refresh(last, now);
            return snapshot;
        }
    }

    private Snapshot refresh(Snapshot last, long now) {
        try {
            long revision = revisions.current();
            if (last != null && last.revision() == revision) {
                return new Snapshot(revision, last.bindings(), now);
            }
            return new Snapshot(revision, loader.load(revision), now);
        } catch (RuntimeException ex) {
            if (last == null) {
                throw ex;
            }
            LOG.warn("AI connections could not be refreshed ({}); keeping revision {}", ex.getClass().getSimpleName(),
                    last.revision());
            return new Snapshot(last.revision(), last.bindings(), now);
        }
    }
}
