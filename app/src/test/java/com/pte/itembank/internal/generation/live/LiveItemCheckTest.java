package com.pte.itembank.internal.generation.live;

import com.pte.itembank.internal.generation.constant.GenerationLiveConstants;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class LiveItemCheckTest {

    private static LiveEvent.Check check(String step, String status) {
        return new LiveEvent.Check(0, step, status, Map.of(), java.util.List.of());
    }

    @Test
    void keepsTheLatestStatusOfEachCheckInTheOrderTheyStarted() {
        LiveItem item = new LiveItem(0);
        item.check(check(GenerationLiveConstants.CHECK_PROMPT, GenerationLiveConstants.CHECK_PASSED));
        item.check(check(GenerationLiveConstants.CHECK_WRITE, GenerationLiveConstants.CHECK_RUNNING));
        item.check(check(GenerationLiveConstants.CHECK_JSON, GenerationLiveConstants.CHECK_PASSED));
        item.check(check(GenerationLiveConstants.CHECK_WRITE, GenerationLiveConstants.CHECK_PASSED));

        assertThat(item.snapshot().checks()).extracting(LiveEvent.Check::step).containsExactly(
                GenerationLiveConstants.CHECK_PROMPT, GenerationLiveConstants.CHECK_WRITE,
                GenerationLiveConstants.CHECK_JSON);
        assertThat(item.snapshot().checks().get(1).status()).isEqualTo(GenerationLiveConstants.CHECK_PASSED);
    }

    @Test
    void aNewPromptStartsANewRound() {
        LiveItem item = new LiveItem(0);
        item.check(check(GenerationLiveConstants.CHECK_PROMPT, GenerationLiveConstants.CHECK_PASSED));
        item.check(check(GenerationLiveConstants.CHECK_RULES, GenerationLiveConstants.CHECK_FAILED));
        item.check(check(GenerationLiveConstants.CHECK_PROMPT, GenerationLiveConstants.CHECK_PASSED));

        assertThat(item.snapshot().checks()).extracting(LiveEvent.Check::step)
                .containsExactly(GenerationLiveConstants.CHECK_PROMPT);
    }

    @Test
    void theRoundCountsTheRoundsBegunNotTheWritersRetries() {
        LiveItem item = new LiveItem(0);
        assertThat(item.snapshot().round()).isZero();

        for (int round = 1; round <= 4; round++) {
            item.check(check(GenerationLiveConstants.CHECK_PROMPT, GenerationLiveConstants.CHECK_PASSED));
            // Each round the JSON is broken once, so the writer is called twice.
            item.begin(com.pte.itembank.internal.generation.llm.LlmRole.GENERATOR, "m");
            item.check(check(GenerationLiveConstants.CHECK_JSON, GenerationLiveConstants.CHECK_FAILED));
            item.begin(com.pte.itembank.internal.generation.llm.LlmRole.GENERATOR, "m");
        }

        assertThat(item.snapshot().round()).isEqualTo(4);
        assertThat(item.snapshot().generator().attempt()).isEqualTo(8);
    }

    @Test
    void eachAgentsTextNamesTheRoundItWasWrittenIn() {
        LiveItem item = new LiveItem(0);
        item.check(check(GenerationLiveConstants.CHECK_PROMPT, GenerationLiveConstants.CHECK_PASSED));
        item.check(check(GenerationLiveConstants.CHECK_PROMPT, GenerationLiveConstants.CHECK_PASSED));
        item.begin(com.pte.itembank.internal.generation.llm.LlmRole.REVIEWER, "m");
        item.append(com.pte.itembank.internal.generation.llm.LlmRole.REVIEWER, "{\"verdict\":\"FAIL\"}");
        // Round 3 is being written while the review of round 2 is the reviewer's latest text.
        item.check(check(GenerationLiveConstants.CHECK_PROMPT, GenerationLiveConstants.CHECK_PASSED));
        item.begin(com.pte.itembank.internal.generation.llm.LlmRole.GENERATOR, "m");

        assertThat(item.snapshot().reviewer().round()).isEqualTo(2);
        assertThat(item.snapshot().generator().round()).isEqualTo(3);
    }

    @Test
    void theReviewOfAnEarlierRoundIsKeptOnceTheReviewerWritesTheNextOne() {
        var reviewer = com.pte.itembank.internal.generation.llm.LlmRole.REVIEWER;
        LiveItem item = new LiveItem(0);
        item.check(check(GenerationLiveConstants.CHECK_PROMPT, GenerationLiveConstants.CHECK_PASSED));
        item.check(check(GenerationLiveConstants.CHECK_REVIEW_PROMPT, GenerationLiveConstants.CHECK_PASSED));
        item.begin(reviewer, "m");
        item.append(reviewer, "{\"verdict\":\"FAIL\"}");
        LiveEvent.Review refused = new LiveEvent.Review(0, GenerationLiveConstants.REVIEW_CONTENT, false, "fix", Map.of());
        item.review(refused);
        assertThat(item.snapshot().pastReview()).isNull();
        item.check(check(GenerationLiveConstants.CHECK_PROMPT, GenerationLiveConstants.CHECK_PASSED));
        // Kept as soon as round 2 begins, with the checks that name round 1's criteria.
        assertThat(item.snapshot().pastReview().checks()).extracting(LiveEvent.Check::step)
                .containsExactly(GenerationLiveConstants.CHECK_REVIEW_PROMPT);

        item.begin(reviewer, "m");

        LiveEvent.ItemSnapshot snapshot = item.snapshot();
        assertThat(snapshot.reviewer().text()).isEmpty();
        assertThat(snapshot.pastReview().round()).isEqualTo(1);
        assertThat(snapshot.pastReview().text()).isEqualTo("{\"verdict\":\"FAIL\"}");
        assertThat(snapshot.pastReview().verdict()).isEqualTo(refused);
        assertThat(snapshot.reviewRound()).isEqualTo(1);
    }

    @Test
    void aRetryOfTheReviewerInTheSameRoundKeepsNoPastReview() {
        var reviewer = com.pte.itembank.internal.generation.llm.LlmRole.REVIEWER;
        LiveItem item = new LiveItem(0);
        item.check(check(GenerationLiveConstants.CHECK_PROMPT, GenerationLiveConstants.CHECK_PASSED));
        item.begin(reviewer, "m");
        item.append(reviewer, "{\"verd");
        item.begin(reviewer, "fallback");

        assertThat(item.snapshot().pastReview()).isNull();
    }

    @Test
    void aWatcherHearsEveryCheck() {
        LiveJob job = new LiveJob(java.time.Instant.EPOCH);
        LiveJobTest.RecordingEmitter watcher = new LiveJobTest.RecordingEmitter();
        job.attach(watcher);

        job.check(new LiveEvent.Check(0, GenerationLiveConstants.CHECK_RULES, GenerationLiveConstants.CHECK_FAILED,
                Map.of(GenerationLiveConstants.FACT_ISSUES, "Passage too short"), java.util.List.of()), java.time.Instant.EPOCH);

        assertThat(watcher.events.get(1)).contains("event:check").contains("Passage too short");
    }

    @Test
    void aNewRoundDropsTheMediaOfTheRoundBefore() {
        LiveItem item = new LiveItem(0);
        item.media(null, java.util.UUID.randomUUID());
        item.check(check(GenerationLiveConstants.CHECK_PROMPT, GenerationLiveConstants.CHECK_PASSED));

        assertThat(item.snapshot().imageRef()).isNull();
    }
}
