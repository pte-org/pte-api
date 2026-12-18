package com.pte.billing;

/**
 * The AI question generation limits a platform admin edits on the AI overview page, each stored as a platform setting.
 * The range is what the settings page accepts; the default is the deployment value used until then. For the batch
 * size and the two daily limits, 0 means unlimited (the batch size then falls back to the hard cap). A batch is cut
 * into as many jobs as it may run at once, so there is no per-job size to set.
 */
public enum QuestionGenerationLimit {

    /** 0 (the default) leaves a batch bounded only by the daily limits and the technical cap of 500. */
    ITEMS_PER_BATCH("question_generation_max_items_per_batch", 0, 0, 500, "questions",
            "Questions one generation batch may ask for"),
    ITEMS_PER_USER_PER_DAY("question_generation_max_items_per_user_per_day", 100, 0, 10_000, "questions",
            "Questions one person may generate per day"),
    ITEMS_PER_DAY("question_generation_max_items_per_day", 300, 0, 100_000, "questions",
            "Questions all users together may generate per day"),
    /** Sizes the worker thread pool by its maximum, so the maximum is a technical cap, not only a form range. */
    CONCURRENT_JOBS("question_generation_max_concurrent_jobs", 3, 1, 20, "jobs",
            "Generation jobs that may run at the same time across the platform"),
    /** At most {@link #CONCURRENT_JOBS}; when several batches run, free slots go to the batch running the fewest. */
    CONCURRENT_JOBS_PER_BATCH("question_generation_max_concurrent_jobs_per_batch", 3, 1, 20, "jobs",
            "Generation jobs of one batch that may run at the same time"),
    /** One write-review round costs up to five calls, so fewer would allow no round at all. */
    CALLS_PER_ITEM("question_generation_max_calls_per_item", 40, 5, 200, "calls",
            "AI calls one generated question may use (writing, review, media)"),
    /**
     * 0 keeps a paused batch until a person resumes or cancels it. The expiry is read when it is checked, so a new
     * value applies to the batches already paused too.
     */
    /** Paint failures and image-review refusals both use an attempt; the image model is slow and costly, hence 5. */
    IMAGE_ATTEMPTS("question_generation_max_image_attempts", 2, 1, 5, "attempts",
            "Times an AI-painted Describe Image picture is tried before giving up"),
    PAUSED_BATCH_EXPIRY_HOURS("question_generation_paused_batch_expiry_hours", 24, 0, 168, "hours",
            "Hours a paused generation batch is kept before it is cancelled (0 keeps it); applies to batches already paused");

    private final String key;
    private final int defaultValue;
    private final int minimum;
    private final int maximum;
    private final String unit;
    private final String description;

    QuestionGenerationLimit(String key, int defaultValue, int minimum, int maximum, String unit, String description) {
        this.key = key;
        this.defaultValue = defaultValue;
        this.minimum = minimum;
        this.maximum = maximum;
        this.unit = unit;
        this.description = description;
    }

    public String key() {
        return key;
    }

    public int defaultValue() {
        return defaultValue;
    }

    public int minimum() {
        return minimum;
    }

    public int maximum() {
        return maximum;
    }

    public String unit() {
        return unit;
    }

    public String description() {
        return description;
    }
}
