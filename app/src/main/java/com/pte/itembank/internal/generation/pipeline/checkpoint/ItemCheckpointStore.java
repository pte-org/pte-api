package com.pte.itembank.internal.generation.pipeline.checkpoint;

import com.pte.itembank.internal.generation.pipeline.JobClaim;
import com.pte.itembank.internal.generation.repository.GenerationJobItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Optional;

/**
 * Keeps and reads what a question has finished. Saving is guarded by the job lease like every other item change, so a
 * worker that lost the job writes nothing. The checkpoint is cleared when the question is saved, fails or is cancelled.
 */
@Service
public class ItemCheckpointStore {

    private final GenerationJobItemRepository items;
    private final Clock clock;

    public ItemCheckpointStore(GenerationJobItemRepository items, Clock clock) {
        this.items = items;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Optional<ItemCheckpoint> load(JobClaim claim, int index) {
        return CheckpointCodec.read(items.findCheckpoint(claim.jobId(), index));
    }

    /** @return false when the worker no longer holds the job */
    @Transactional
    public boolean save(JobClaim claim, int index, ItemCheckpoint checkpoint) {
        return items.saveCheckpoint(claim.jobId(), index, CheckpointCodec.write(checkpoint), claim.workerId(),
                clock.instant()) > 0;
    }
}
