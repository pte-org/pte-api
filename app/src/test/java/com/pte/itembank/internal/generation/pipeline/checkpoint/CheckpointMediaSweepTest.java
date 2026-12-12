package com.pte.itembank.internal.generation.pipeline.checkpoint;

import com.pte.itembank.internal.generation.media.MediaRenderer;
import com.pte.itembank.internal.generation.media.RenderedMedia;
import com.pte.itembank.internal.generation.repository.GenerationJobItemRepository;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CheckpointMediaSweepTest {

    private final GenerationJobItemRepository items = mock(GenerationJobItemRepository.class);
    private final MediaRenderer media = mock(MediaRenderer.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final CheckpointMediaSweep sweep = new CheckpointMediaSweep(items, media, transactions);
    private final UUID owner = UUID.randomUUID();

    @SuppressWarnings("unchecked")
    private void runTransactionsInline() {
        doAnswer(call -> {
            ((Consumer<Object>) call.getArgument(0)).accept(null);
            return null;
        }).when(transactions).executeWithoutResult(any());
    }

    @Test
    void theMediaOfACancelledQuestionIsRemovedByItsOwnerThenTheCheckpointCleared() {
        runTransactionsInline();
        RenderedMedia kept = new RenderedMedia(UUID.randomUUID(), null, Map.of());
        String checkpoint = CheckpointCodec.write(new ItemCheckpoint(ItemCheckpoint.Stage.MEDIA, 1, null, null,
                new com.pte.itembank.internal.generation.pipeline.GeneratedItem(null, null, null, null), null, kept,
                2));
        when(items.findEndedWithCheckpoint(any())).thenReturn(List.<Object[]>of(new Object[] {7L, owner, checkpoint}));

        sweep.tick();

        verify(media).discard(eq(kept), argThat((CurrentUser user) -> owner.equals(user.userId())));
        verify(items).clearCheckpoint(7L);
    }

    @Test
    void aCheckpointWithoutMediaIsOnlyCleared() {
        runTransactionsInline();
        String checkpoint = CheckpointCodec.write(new ItemCheckpoint(ItemCheckpoint.Stage.WRITTEN, 1, null, null,
                new com.pte.itembank.internal.generation.pipeline.GeneratedItem(null, null, null, null), null, null,
                4));

        sweep.sweep(8L, owner, checkpoint);

        verify(media, never()).discard(any(RenderedMedia.class), any());
        verify(items).clearCheckpoint(8L);
    }
}
