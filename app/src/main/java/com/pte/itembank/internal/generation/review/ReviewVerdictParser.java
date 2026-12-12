package com.pte.itembank.internal.generation.review;

import com.pte.itembank.domain.enums.CefrLevel;
import com.pte.itembank.internal.generation.constant.QuestionGenerationConstants;
import com.pte.itembank.internal.generation.exception.GenerationRequestInvalidException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.Map;

/**
 * Parses the reviewer's JSON response. Enforces fail-closed rules:
 * - If verdict is PASS but any check has ok=false, coerce to FAIL.
 * - If estimated CEFR differs 2+ bands from target, FAIL.
 * - If any required check is missing, FAIL.
 * The checks are the criteria of the reviewer prompt in use and the requirements of the task prompt: a criterion an
 * editor adds fails the question when the reviewer marks it not ok, and one an editor removed no longer counts.
 */
@Component
public class ReviewVerdictParser {

    private final ObjectMapper objectMapper;

    public ReviewVerdictParser() {
        this.objectMapper = new ObjectMapper();
    }

    /** Reads a reply to the shipped checklist: the six built-in checks are required and every other one counts. */
    public ReviewVerdict parse(String jsonResponse, CefrLevel targetCefr) {
        return parse(jsonResponse, targetCefr, null);
    }

    /**
     * Reads a reply to the criteria in use: each of {@code expected} is required, and a check the reviewer adds that is
     * not among them (a criterion an editor removed) is ignored. With {@code expected} null, the built-in checks are
     * required and every check in the reply counts.
     */
    public ReviewVerdict parse(String jsonResponse, CefrLevel targetCefr, Collection<String> expected) {
        try {
            JsonNode root = objectMapper.readTree(jsonResponse);

            String verdict = root.path("verdict").asText("FAIL").toUpperCase();
            Collection<String> required = expected != null ? expected
                    : ReviewPromptContent.CHECKS.stream().map(ReviewPromptContent.Check::key).toList();
            Map<String, ReviewVerdict.CheckResult> checks = parseChecks(root.path("checks"), required, expected == null);
            String fixSuggestion = root.path("fixSuggestion").asText("");

            // Fail-closed: if any check is missing or ok=false, make it FAIL
            boolean missingRequired = required.stream().anyMatch(key -> !root.path("checks").has(key));
            if (missingRequired || checks.values().stream().anyMatch(check -> !check.ok())) {
                verdict = "FAIL";
            } else if (root.has("verdict")) {
                // Every check passed: a FAIL then only asks for a harder item, which stays a note in fixSuggestion.
                verdict = "PASS";
            }

            // Fail-closed: if CEFR is out of range, make it FAIL
            ReviewVerdict candidate = new ReviewVerdict(verdict, checks, fixSuggestion);
            if (candidate.isEstimatedCefrOutOfBands(targetCefr)) {
                verdict = "FAIL";
            }

            return new ReviewVerdict(verdict, checks, fixSuggestion);
        } catch (Exception e) {
            throw new GenerationRequestInvalidException(
                    QuestionGenerationConstants.GENERATION_REVIEW_PARSING_FAILED,
                    "Could not parse reviewer response");
        }
    }

    private Map<String, ReviewVerdict.CheckResult> parseChecks(JsonNode checksNode, Collection<String> required,
                                                               boolean countOthers) {
        Map<String, ReviewVerdict.CheckResult> checks = new LinkedHashMap<>();
        Set<String> names = new LinkedHashSet<>(required);
        if (countOthers) {
            checksNode.propertyNames().forEach(names::add);
        }
        for (String checkName : names) {
            JsonNode checkNode = checksNode.path(checkName);
            // A line the reviewer cannot judge is reported as not applicable and does not decide the verdict.
            boolean applicable = checkNode.path("applicable").asBoolean(true);
            boolean ok = !applicable || checkNode.path("ok").asBoolean(false);
            String note = checkNode.path("note").asText("");
            String estimated = checkNode.path("estimated").asText(null);
            checks.put(checkName, new ReviewVerdict.CheckResult(ok, note, estimated, applicable));
        }

        return checks;
    }
}
