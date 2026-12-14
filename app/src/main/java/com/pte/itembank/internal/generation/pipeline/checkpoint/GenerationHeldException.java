package com.pte.itembank.internal.generation.pipeline.checkpoint;

/** The job runs step by step and the question just finished a step: it stops here and waits for Continue. */
public class GenerationHeldException extends RuntimeException {

    private final String stage;

    public GenerationHeldException(String stage) {
        super(null, null, false, false);
        this.stage = stage;
    }

    /** Where the job waits, "index:STAGE". */
    public String stage() {
        return stage;
    }
}
