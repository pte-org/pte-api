package com.pte.itembank.internal.generation.job;

import com.pte.itembank.internal.generation.batch.QuestionGenerationBatchQueryService;
import com.pte.itembank.internal.generation.constant.QuestionGenerationConstants;
import com.pte.itembank.internal.generation.domain.BatchStatus;
import com.pte.itembank.internal.generation.domain.QuestionGenerationBatch;
import com.pte.itembank.internal.generation.domain.QuestionGenerationJob;
import com.pte.itembank.internal.generation.dto.GenerationJobResponse;
import com.pte.itembank.internal.generation.exception.GenerationJobNotFoundException;
import com.pte.itembank.internal.generation.exception.GenerationRequestInvalidException;
import com.pte.itembank.internal.generation.pipeline.checkpoint.ItemCheckpoint;
import com.pte.itembank.internal.generation.pipeline.checkpoint.StepHolds;
import com.pte.itembank.internal.generation.repository.GenerationBatchRepository;
import com.pte.itembank.internal.generation.repository.GenerationJobItemRepository;
import com.pte.itembank.internal.generation.repository.GenerationJobRepository;
import com.pte.shared.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Step by step on the server: a job (or every child of a batch) stops after each step of a question and waits for
 * Continue. A Continue that arrives before the job reaches that step is kept, so the job goes past it without
 * stopping. While its batch is paused a job is not queued by a Continue: it only stops waiting, and runs on resume.
 */
@Service
public class StepByStepService {

    /** Ids no job or batch has, for the "job or batch" queries asked about only one of them. */
    private static final long NONE = -1L;

    private final GenerationJobRepository jobs;
    private final GenerationJobItemRepository items;
    private final GenerationBatchRepository batches;
    private final QuestionGenerationBatchQueryService batchQueries;

    public StepByStepService(GenerationJobRepository jobs, GenerationJobItemRepository items,
                             GenerationBatchRepository batches, QuestionGenerationBatchQueryService batchQueries) {
        this.jobs = jobs;
        this.items = items;
        this.batches = batches;
        this.batchQueries = batchQueries;
    }

    /** Turns step by step on or off for a job outside a batch; off lets a job waiting at a step go on. */
    @Transactional
    public GenerationJobResponse setForJob(UUID publicId, boolean on, CurrentUser caller) {
        QuestionGenerationJob job = owned(publicId, caller);
        if (job.getBatchId() != null) {
            setBatch(job.getBatchId(), on);
        } else {
            jobs.setStepByStep(job.getId(), NONE, on);
            if (!on) {
                jobs.continueAllHeld(job.getId(), NONE);
            }
        }
        return response(publicId);
    }

    /** Turns step by step on or off for every child of a batch. */
    @Transactional
    public void setForBatch(UUID publicId, boolean on, CurrentUser caller) {
        setBatch(batchQueries.require(publicId, caller).getId(), on);
    }

    /** Continue for question {@code index} of the job at {@code stage}: it goes on, now or when it gets there. */
    @Transactional
    public GenerationJobResponse continueJob(UUID publicId, int index, String stage, CurrentUser caller) {
        QuestionGenerationJob job = owned(publicId, caller);
        String key = StepHolds.key(index, stageOf(stage));
        if (job.getBatchId() != null && halted(job.getBatchId())) {
            jobs.unhold(job.getId(), NONE, key);
        } else if (jobs.continueHeld(job.getId(), key) == 0) {
            jobs.continueEarly(job.getId(), key);
        }
        return response(publicId);
    }

    private void setBatch(long batchId, boolean on) {
        QuestionGenerationBatch batch = batches.findByIdForUpdate(batchId).orElseThrow(GenerationJobNotFoundException::new);
        batch.setStepByStep(on);
        jobs.setStepByStep(NONE, batchId, on);
        if (!on) {
            if (BatchStatus.HALTED.contains(batch.getStatus())) {
                jobs.unhold(NONE, batchId, null);
            } else {
                jobs.continueAllHeld(NONE, batchId);
            }
        }
    }

    private boolean halted(long batchId) {
        return batches.findById(batchId).map(batch -> BatchStatus.HALTED.contains(batch.getStatus())).orElse(false);
    }

    private QuestionGenerationJob owned(UUID publicId, CurrentUser caller) {
        QuestionGenerationJob job = jobs.findByPublicIdAndDeletedFalse(publicId)
                .orElseThrow(GenerationJobNotFoundException::new);
        GenerationAccessPolicy.requireAccess(caller, job);
        return job;
    }

    private static ItemCheckpoint.Stage stageOf(String stage) {
        try {
            return ItemCheckpoint.Stage.valueOf(stage);
        } catch (IllegalArgumentException | NullPointerException unknown) {
            throw new GenerationRequestInvalidException(QuestionGenerationConstants.GENERATION_STEP_UNKNOWN,
                    QuestionGenerationConstants.GENERATION_STEP_UNKNOWN_MESSAGE);
        }
    }

    private GenerationJobResponse response(UUID publicId) {
        QuestionGenerationJob job = jobs.findByPublicIdAndDeletedFalse(publicId)
                .orElseThrow(GenerationJobNotFoundException::new);
        return GenerationJobResponse.from(job, items.findByJobIdOrderByItemIndexAsc(job.getId()));
    }
}
