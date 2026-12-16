package com.pte.itembank.internal.generation.pipeline.checkpoint;

import com.pte.itembank.internal.generation.pipeline.JobClaim;
import com.pte.itembank.internal.generation.repository.GenerationJobRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * A question finished a step: what it finished is kept, and a job that runs step by step stops there to wait for
 * Continue. A Continue that came before the job got there lets it go on without stopping.
 */
@Service
public class StepHolds {

    private final ItemCheckpointStore checkpoints;
    private final GenerationJobRepository jobs;

    public StepHolds(ItemCheckpointStore checkpoints, GenerationJobRepository jobs) {
        this.checkpoints = checkpoints;
        this.jobs = jobs;
    }

    /** What the question finished in an earlier run of its job; empty when it starts from the beginning. */
    public Optional<ItemCheckpoint> load(JobClaim claim, int index) {
        return checkpoints.load(claim, index);
    }

    /** A question starts a new round: a Continue kept for the round before is dropped (see the repository). */
    @Transactional
    public void newRound(JobClaim claim) {
        jobs.clearEarlyContinue(claim.jobId());
    }

    /** "index:STAGE": the step of one question a job waits at. */
    public static String key(int index, ItemCheckpoint.Stage stage) {
        return index + ":" + stage.name();
    }

    /**
     * Keeps the checkpoint, then stops the question when its job runs step by step.
     *
     * @throws GenerationHeldException to stop and wait for Continue
     */
    // The checkpoint must outlive the stop: without this, the stop would roll it back and Continue would start over.
    @Transactional(noRollbackFor = GenerationHeldException.class)
    public void reached(JobClaim claim, int index, ItemCheckpoint checkpoint) {
        checkpoints.save(claim, index, checkpoint);
        // A question with no audio or image has no media step on screen to stop at: it goes straight on to saving.
        boolean noMediaStep = checkpoint.stage() == ItemCheckpoint.Stage.MEDIA && checkpoint.media() == null;
        if (noMediaStep || !jobs.isStepByStep(claim.jobId())) {
            return;
        }
        String key = key(index, checkpoint.stage());
        if (jobs.useEarlyContinue(claim.jobId(), key) == 0) {
            throw new GenerationHeldException(key);
        }
    }
}
