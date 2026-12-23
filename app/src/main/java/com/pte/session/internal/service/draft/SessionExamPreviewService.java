package com.pte.session.internal.service.draft;

import com.pte.assessment.AssessmentService;
import com.pte.assessment.ExamCompositionService;
import com.pte.assessment.dto.response.ResolvedExamItemResponse;
import com.pte.assessment.dto.response.SnapshotContentResponse;
import com.pte.itembank.ItembankService;
import com.pte.session.domain.ExamSession;
import com.pte.session.internal.constant.SessionConstants;
import com.pte.session.internal.dto.response.ExamAnswerKeyResponse;
import com.pte.session.internal.dto.response.ExamPreviewResponse;
import com.pte.session.internal.exception.draft.GenerationNotReadyException;
import com.pte.session.internal.service.SessionLifecycleService;
import com.pte.shared.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Builds the centre's view of its exam: an answer-free preview, and the answer key as a separate read. */
@Service
public class SessionExamPreviewService {

    private static final long MEDIA_URL_TTL_SECONDS = 3600;

    private final SessionLifecycleService sessionLifecycleService;
    private final AssessmentService assessmentService;
    private final ExamCompositionService compositionService;
    private final ItembankService itembankService;
    private final ExamItemAnswerReader answerReader;
    private final ExamItemIssueCheck issueCheck;
    private final JsonMapper jsonMapper;

    public SessionExamPreviewService(SessionLifecycleService sessionLifecycleService,
            AssessmentService assessmentService, ExamCompositionService compositionService,
            ItembankService itembankService, ExamItemAnswerReader answerReader, ExamItemIssueCheck issueCheck,
            JsonMapper jsonMapper) {
        this.sessionLifecycleService = sessionLifecycleService;
        this.assessmentService = assessmentService;
        this.compositionService = compositionService;
        this.itembankService = itembankService;
        this.answerReader = answerReader;
        this.issueCheck = issueCheck;
        this.jsonMapper = jsonMapper;
    }

    @Transactional(readOnly = true)
    public ExamPreviewResponse preview(UUID sessionPublicId, CurrentUser caller) {
        ExamSession session = findGenerated(sessionPublicId, caller);
        SnapshotContentResponse snapshot = assessmentService.getFullContent(session.getExamVersionPublicId());
        List<ResolvedExamItemResponse> resolved = resolveItems(snapshot, session);
        Map<UUID, String> cefrLevels = itembankService.cefrLevels(resolved.stream()
                .map(ResolvedExamItemResponse::sourceQuestionPublicId).filter(Objects::nonNull).distinct().toList());
        List<ExamPreviewResponse.Item> items = resolved.stream()
                .map(item -> toPreviewItem(item, item.sourceQuestionPublicId() == null ? null
                        : cefrLevels.get(item.sourceQuestionPublicId())))
                .toList();
        return new ExamPreviewResponse(snapshot.publicId(), snapshot.name(), snapshot.version(), items,
                compositionService.find(snapshot.publicId()).orElse(null));
    }

    /** The answer key of the caller's own exam, readable before the exam so a wrong key can be reported in time. */
    @Transactional(readOnly = true)
    public ExamAnswerKeyResponse answerKey(UUID sessionPublicId, CurrentUser caller) {
        ExamSession session = findGenerated(sessionPublicId, caller);
        SnapshotContentResponse snapshot = assessmentService.getFullContent(session.getExamVersionPublicId());
        return new ExamAnswerKeyResponse(snapshot.publicId(),
                resolveItems(snapshot, session).stream().map(answerReader::read).toList());
    }

    private ExamSession findGenerated(UUID sessionPublicId, CurrentUser caller) {
        ExamSession session = sessionLifecycleService.findOwned(sessionPublicId, caller);
        if (session.getExamVersionPublicId() == null) {
            throw new GenerationNotReadyException();
        }
        return session;
    }

    private List<ResolvedExamItemResponse> resolveItems(SnapshotContentResponse snapshot, ExamSession session) {
        return assessmentService.resolveExamItems(snapshot, MEDIA_URL_TTL_SECONDS, session.getTenantId());
    }

    private ExamPreviewResponse.Item toPreviewItem(ResolvedExamItemResponse item, String cefrLevel) {
        return new ExamPreviewResponse.Item(
                item.orderIndex(),
                item.snapshotItemPublicId(),
                item.section(),
                item.taskType(),
                item.taskTypeCode(),
                item.taskTypeDisplayName(),
                item.title(),
                item.promptText(),
                item.audioUrl(),
                item.imageUrl(),
                item.minWordCount(),
                item.maxWordCount(),
                parseOptions(item.optionsJson()),
                item.sourceQuestionPublicId(),
                item.taskTypeKey(),
                item.runtime(),
                item.runtimeMappingVersion(),
                item.runtimeMappingStatus(),
                item.prepSeconds(),
                item.responseSeconds(),
                item.preListenSeconds(),
                item.preRecordSeconds(),
                item.audioDurationSeconds(),
                item.audioUrlExpiresAt(),
                item.imageUrlExpiresAt(),
                item.taskTypeInstruction(),
                cefrLevel,
                issueCheck.check(item));
    }

    private List<ExamPreviewResponse.Option> parseOptions(String optionsJson) {
        if (optionsJson == null || optionsJson.isBlank()) {
            return List.of();
        }
        try {
            JsonNode root = jsonMapper.readTree(optionsJson);
            if (root == null || !root.isArray()) {
                return List.of();
            }
            List<ExamPreviewResponse.Option> options = new ArrayList<>();
            for (JsonNode node : root) {
                JsonNode text = node.get("text");
                if (text == null || !text.isTextual()) {
                    continue;
                }
                JsonNode orderIndex = node.get("orderIndex");
                JsonNode blankIndex = node.get("blankIndex");
                options.add(new ExamPreviewResponse.Option(
                        orderIndex == null ? options.size() : orderIndex.asInt(options.size()),
                        blankIndex == null || blankIndex.isNull() ? null : blankIndex.asInt(),
                        text.asString()));
            }
            return List.copyOf(options);
        } catch (JacksonException exception) {
            throw new IllegalStateException(SessionConstants.PUBLISHED_EXAM_OPTIONS_READ_FAILED, exception);
        }
    }
}
