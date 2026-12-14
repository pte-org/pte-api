package com.pte.itembank.internal.generation.pipeline.checkpoint;

import com.pte.itembank.internal.generation.constant.BatchGenerationConstants;
import com.pte.itembank.internal.generation.media.MediaRenderer;
import com.pte.itembank.internal.generation.repository.GenerationJobItemRepository;
import com.pte.shared.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

/**
 * A question that ends without being saved (its job or batch cancelled, expired or failed) keeps its checkpoint, and
 * with it the audio or image made for it. This sweep removes that media and then clears the checkpoint, so no file is
 * left unused, whichever way the question ended (a worker that died included). The media is removed outside any
 * transaction; a removal that fails is logged by the renderer and the checkpoint is still cleared.
 */
@Component
@ConditionalOnProperty(prefix = "itembank.generation", name = "enabled", havingValue = "true")
public class CheckpointMediaSweep {

    private static final Logger LOG = LoggerFactory.getLogger(CheckpointMediaSweep.class);
    /** Questions handled per run; the next run takes the rest. */
    static final int BATCH_SIZE = 50;

    private final GenerationJobItemRepository items;
    private final MediaRenderer media;
    private final TransactionTemplate transactions;

    public CheckpointMediaSweep(GenerationJobItemRepository items, MediaRenderer media,
                                TransactionTemplate transactions) {
        this.items = items;
        this.media = media;
        this.transactions = transactions;
    }

    @Scheduled(fixedDelayString = BatchGenerationConstants.RECONCILE_DELAY_PROPERTY,
            initialDelayString = BatchGenerationConstants.RECONCILE_DELAY_PROPERTY)
    public void tick() {
        List<Object[]> ended = items.findEndedWithCheckpoint(PageRequest.of(0, BATCH_SIZE));
        for (Object[] row : ended) {
            try {
                sweep((Long) row[0], (UUID) row[1], (String) row[2]);
            } catch (RuntimeException failure) {
                LOG.warn("Checkpoint media sweep failed: itemId={}, errorType={}", row[0],
                        failure.getClass().getSimpleName());
            }
        }
    }

    void sweep(long itemId, UUID owner, String checkpoint) {
        CheckpointCodec.read(checkpoint).map(ItemCheckpoint::media)
                .ifPresent(kept -> media.discard(kept, new CurrentUser(owner, null, List.of())));
        transactions.executeWithoutResult(status -> items.clearCheckpoint(itemId));
    }
}
