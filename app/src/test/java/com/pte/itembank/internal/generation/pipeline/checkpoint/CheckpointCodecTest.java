package com.pte.itembank.internal.generation.pipeline.checkpoint;

import com.pte.itembank.domain.enums.CefrLevel;
import com.pte.itembank.domain.enums.QuestionPool;
import com.pte.itembank.dto.request.CreateQuestionRequest;
import com.pte.itembank.internal.generation.draft.ItemDraft;
import com.pte.itembank.internal.generation.media.RenderedMedia;
import com.pte.itembank.internal.generation.pipeline.GeneratedItem;
import com.pte.itembank.internal.generation.pipeline.GenerationRequest;
import com.pte.itembank.internal.generation.review.ReviewVerdict;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CheckpointCodecTest {

    private static final GenerationRequest REQUEST = new GenerationRequest(UUID.randomUUID(), 0, "MC_READING_SINGLE",
            CefrLevel.B2, QuestionPool.EXAM, "Oceans", "Weather", null);

    private static GeneratedItem item(ItemDraft draft) {
        return new GeneratedItem(new CreateQuestionRequest("MC_READING_SINGLE", "prompt", null, null, null, null,
                null, null, null), "stimulus", "Oceans", "AI", draft, Map.of("voice", "af_heart"));
    }

    @Test
    void aReviewedQuestionComesBackWithItsDraftVerdictAndBudget() {
        ItemDraft draft = new ItemDraft.ChoiceDraft("Oceans", "Whales sing.", "What do whales do?",
                List.of("Sing", "Fly"), List.of(0));
        ReviewVerdict verdict = new ReviewVerdict("PASS",
                Map.of("clarity", new ReviewVerdict.CheckResult(true, "Clear")), "", Map.of("req-1", "About animals"),
                false);
        ItemCheckpoint checkpoint = new ItemCheckpoint(ItemCheckpoint.Stage.REVIEWED, 2, "Shorter please", REQUEST,
                item(draft), verdict, null, 7);

        ItemCheckpoint read = CheckpointCodec.read(CheckpointCodec.write(checkpoint)).orElseThrow();

        assertThat(read.stage()).isEqualTo(ItemCheckpoint.Stage.REVIEWED);
        assertThat(read.round()).isEqualTo(2);
        assertThat(read.feedback()).isEqualTo("Shorter please");
        assertThat(read.callsLeft()).isEqualTo(7);
        assertThat(read.request()).isEqualTo(REQUEST);
        assertThat(read.item().draft()).isEqualTo(draft);
        assertThat(read.item().question()).isEqualTo(checkpoint.item().question());
        assertThat(read.verdict().isPassed()).isTrue();
        assertThat(read.verdict().requirements()).containsEntry("req-1", "About animals");
    }

    @Test
    void theMediaIsKeptWithoutTheImageBytes() {
        RenderedMedia media = new RenderedMedia(UUID.randomUUID(), UUID.randomUUID(), Map.of("chartType", "bar"),
                new byte[] {1, 2, 3});
        ItemCheckpoint checkpoint = new ItemCheckpoint(ItemCheckpoint.Stage.MEDIA, 1, null, REQUEST, item(null), null,
                media, 3);

        ItemCheckpoint read = CheckpointCodec.read(CheckpointCodec.write(checkpoint)).orElseThrow();

        assertThat(read.media().audioPromptRef()).isEqualTo(media.audioPromptRef());
        assertThat(read.media().imagePromptRef()).isEqualTo(media.imagePromptRef());
        assertThat(read.media().imagePng()).isNull();
        assertThat(read.item().draft()).isNull();
        assertThat(read.feedback()).isNull();
    }

    @Test
    void anUnreadableCheckpointIsDroppedSoTheQuestionStartsOver() {
        assertThat(CheckpointCodec.read(null)).isEmpty();
        assertThat(CheckpointCodec.read("{not json")).isEmpty();
        assertThat(CheckpointCodec.read("{\"stage\":\"LATER\"}")).isEmpty();
    }
}
