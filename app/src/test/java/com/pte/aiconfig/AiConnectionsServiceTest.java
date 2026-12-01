package com.pte.aiconfig;

import com.pte.aiconfig.internal.repository.AiConfigRevisionRepository;
import com.pte.aiconfig.internal.snapshot.AiProviderSeeder;
import com.pte.aiconfig.internal.snapshot.SnapshotLoader;
import com.pte.shared.ai.AiBinding;
import com.pte.shared.ai.AiConnection;
import com.pte.shared.ai.AiFeature;
import com.pte.shared.ai.AiProviderKind;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiConnectionsServiceTest {

    private final SnapshotLoader loader = mock(SnapshotLoader.class);
    private final AiConfigRevisionRepository revisions = mock(AiConfigRevisionRepository.class);
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-11-30T00:00:00Z"));
    private final Clock clock = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    };
    private final AiConnectionsService service =
            new AiConnectionsService(loader, revisions, mock(AiProviderSeeder.class), clock);

    private static Map<AiFeature, AiBinding> chatOn(String model, long revision) {
        AiConnection connection = new AiConnection(null, "Capstone", AiProviderKind.OPENAI_COMPATIBLE,
                "https://gateway.example/v1", null, "k", model);
        return Map.of(AiFeature.CHAT, new AiBinding(AiFeature.CHAT, connection, null, revision));
    }

    @Test
    void aMovedRevisionReloadsButOnlyAfterTheCheckInterval() {
        when(revisions.current()).thenReturn(1L, 2L);
        when(loader.load(1L)).thenReturn(chatOn("old", 1));
        when(loader.load(2L)).thenReturn(chatOn("new", 2));

        assertThat(service.resolve(AiFeature.CHAT).orElseThrow().primary().model()).isEqualTo("old");
        assertThat(service.resolve(AiFeature.CHAT).orElseThrow().primary().model()).isEqualTo("old");
        now.set(now.get().plusSeconds(2));

        assertThat(service.resolve(AiFeature.CHAT).orElseThrow().primary().model()).isEqualTo("new");
        verify(revisions, times(2)).current();
    }

    @Test
    void anUnchangedRevisionKeepsTheCachedBindingsWithoutReloading() {
        when(revisions.current()).thenReturn(5L);
        when(loader.load(5L)).thenReturn(chatOn("m", 5));

        service.resolve(AiFeature.CHAT);
        now.set(now.get().plusSeconds(2));
        service.resolve(AiFeature.CHAT);

        verify(loader, times(1)).load(anyLong());
    }

    @Test
    void invalidateChecksTheRevisionOnTheNextCall() {
        when(revisions.current()).thenReturn(1L, 2L);
        when(loader.load(1L)).thenReturn(chatOn("old", 1));
        when(loader.load(2L)).thenReturn(chatOn("new", 2));
        service.resolve(AiFeature.CHAT);

        service.invalidate();

        assertThat(service.resolve(AiFeature.CHAT).orElseThrow().primary().model()).isEqualTo("new");
    }

    @Test
    void aFailedRefreshKeepsTheLastGoodBindings() {
        when(revisions.current()).thenReturn(1L).thenThrow(new IllegalStateException("db down"));
        when(loader.load(1L)).thenReturn(chatOn("kept", 1));
        service.resolve(AiFeature.CHAT);
        now.set(now.get().plusSeconds(2));

        assertThat(service.resolve(AiFeature.CHAT).orElseThrow().primary().model()).isEqualTo("kept");
    }

    @Test
    void anUnboundFeatureResolvesToEmpty() {
        when(revisions.current()).thenReturn(1L);
        when(loader.load(1L)).thenReturn(chatOn("m", 1));

        assertThat(service.resolve(AiFeature.SCORING_AUDIO)).isEmpty();
    }
}
