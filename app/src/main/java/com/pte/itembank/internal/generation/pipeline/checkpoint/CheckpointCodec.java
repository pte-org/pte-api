package com.pte.itembank.internal.generation.pipeline.checkpoint;

import com.pte.itembank.dto.request.CreateQuestionRequest;
import com.pte.itembank.internal.generation.draft.ItemDraft;
import com.pte.itembank.internal.generation.media.RenderedMedia;
import com.pte.itembank.internal.generation.pipeline.GeneratedItem;
import com.pte.itembank.internal.generation.pipeline.GenerationRequest;
import com.pte.itembank.internal.generation.review.ReviewVerdict;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * A checkpoint as JSON and back. A draft is one of the {@link ItemDraft} records, so its record name is stored next to
 * it; the draft itself keeps the JSON shape it has everywhere else. A checkpoint that cannot be read is dropped: the
 * question is then written again, as before checkpoints existed.
 */
public final class CheckpointCodec {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Map<String, Class<?>> DRAFT_TYPES = Arrays.stream(ItemDraft.class.getPermittedSubclasses())
            .collect(Collectors.toMap(Class::getSimpleName, Function.identity()));

    private CheckpointCodec() {
    }

    public static String write(ItemCheckpoint checkpoint) {
        ObjectNode root = JSON.createObjectNode();
        root.put("stage", checkpoint.stage().name());
        root.put("round", checkpoint.round());
        root.put("feedback", checkpoint.feedback());
        root.put("callsLeft", checkpoint.callsLeft());
        root.set("request", JSON.valueToTree(checkpoint.request()));
        root.set("item", item(checkpoint.item()));
        root.set("verdict", JSON.valueToTree(checkpoint.verdict()));
        root.set("media", JSON.valueToTree(checkpoint.media()));
        return JSON.writeValueAsString(root);
    }

    public static Optional<ItemCheckpoint> read(String json) {
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode root = JSON.readTree(json);
            JsonNode feedback = root.path("feedback");
            return Optional.of(new ItemCheckpoint(
                    ItemCheckpoint.Stage.valueOf(root.path("stage").asText()),
                    root.path("round").asInt(1),
                    feedback.isNull() || feedback.isMissingNode() ? null : feedback.asText(),
                    JSON.treeToValue(root.path("request"), GenerationRequest.class),
                    item(root.path("item")),
                    nullable(root.path("verdict"), ReviewVerdict.class),
                    nullable(root.path("media"), RenderedMedia.class),
                    root.path("callsLeft").asInt(0)));
        } catch (RuntimeException unreadable) {
            return Optional.empty();
        }
    }

    private static ObjectNode item(GeneratedItem item) {
        ObjectNode node = JSON.createObjectNode();
        node.set("question", JSON.valueToTree(item.question()));
        node.put("stimulusText", item.stimulusText());
        node.put("topic", item.topic());
        node.put("source", item.source());
        node.set("mediaMeta", JSON.valueToTree(item.mediaMeta()));
        if (item.draft() != null) {
            node.put("draftType", item.draft().getClass().getSimpleName());
            node.set("draft", JSON.valueToTree(item.draft()));
        }
        return node;
    }

    @SuppressWarnings("unchecked")
    private static GeneratedItem item(JsonNode node) {
        Class<?> draftType = DRAFT_TYPES.get(node.path("draftType").asText(""));
        ItemDraft draft = draftType == null ? null : (ItemDraft) JSON.treeToValue(node.path("draft"), draftType);
        Map<String, Object> mediaMeta = nullable(node.path("mediaMeta"), Map.class);
        return new GeneratedItem(JSON.treeToValue(node.path("question"), CreateQuestionRequest.class),
                text(node.path("stimulusText")), text(node.path("topic")), text(node.path("source")), draft, mediaMeta);
    }

    private static <T> T nullable(JsonNode node, Class<T> type) {
        return node.isNull() || node.isMissingNode() ? null : JSON.treeToValue(node, type);
    }

    private static String text(JsonNode node) {
        return node.isNull() || node.isMissingNode() ? null : node.asText();
    }
}
