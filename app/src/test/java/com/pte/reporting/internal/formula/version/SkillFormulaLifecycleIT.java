package com.pte.reporting.internal.formula.version;

import com.pte.reporting.ScoreRounding;
import com.pte.reporting.SkillFormulaProvider;
import com.pte.reporting.domain.SkillFormulaVersion;
import com.pte.reporting.domain.SkillFormulaVersion.Status;
import com.pte.reporting.internal.formula.FormulaBlock;
import com.pte.reporting.internal.formula.FormulaConstants;
import com.pte.reporting.internal.formula.dto.FormulaCreateRequest;
import com.pte.reporting.internal.formula.dto.FormulaUpdateRequest;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import javax.sql.DataSource;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static com.pte.reporting.internal.formula.FormulaBlock.number;
import static com.pte.reporting.internal.formula.FormulaBlock.operator;
import static com.pte.reporting.internal.formula.FormulaBlock.variable;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

/**
 * V80 and the lifecycle on a real PostgreSQL: the mapping matches the table, the triggers and the single-ACTIVE
 * index hold, and the retire-then-activate order works. Runs in a throwaway container.
 */
@Testcontainers(disabledWithoutDocker = true)
class SkillFormulaLifecycleIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static final List<FormulaBlock> FLAT = List.of(number("20"), operator("+"), number("30"));

    private static AnnotationConfigApplicationContext context;
    private static JdbcTemplate jdbc;
    private static SkillFormulaDraftService drafts;
    private static SkillFormulaApprovalService approvals;
    private static SkillFormulaVersionRepository versions;

    private final CurrentUser staff = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_STAFF"));
    private final CurrentUser manager = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_MANAGER"));

    @BeforeAll
    static void start() {
        context = SkillFormulaPostgresContext.start(POSTGRES);
        jdbc = new JdbcTemplate(context.getBean(DataSource.class));
        drafts = context.getBean(SkillFormulaDraftService.class);
        approvals = context.getBean(SkillFormulaApprovalService.class);
        versions = context.getBean(SkillFormulaVersionRepository.class);
    }

    @AfterAll
    static void stop() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    void aDraftIsEditedSubmittedAndActivatedAndTheOldVersionRetires() {
        SkillFormulaVersion previous = active();
        SkillFormulaVersion draft = newDraft(staff);
        assertThat(draft.getName()).isEqualTo("Draft");
        assertThat(previous.getName()).isNotBlank();

        SkillFormulaVersion edited = drafts.updateDraft(draft.getPublicId(),
                change(FLAT, ScoreRounding.FLOOR, draft.getLockVersion()), staff);
        assertThat(edited.getExpression()).isEqualTo("20 + 30");
        SkillFormulaVersion submitted = approvals.submit(draft.getPublicId(), staff);
        approvals.activate(draft.getPublicId(), previous.getPublicId(), submitted.getLockVersion(), manager);

        assertThat(statusOf(previous.getPublicId())).isEqualTo("RETIRED");
        assertThat(statusOf(draft.getPublicId())).isEqualTo("ACTIVE");
        assertThat(context.getBean(SkillFormulaProvider.class).active().expression()).isEqualTo("20 + 30");
        verify(context.getBean(AuditLogService.class)).record(eq(manager), eq(FormulaConstants.AUDIT_AGGREGATE),
                eq(draft.getPublicId().toString()), eq(FormulaConstants.AUDIT_ACTIVATE), any());
    }

    @Test
    void theDatabaseProtectsActiveAndRetiredRows() {
        UUID active = active().getPublicId();

        assertThatThrownBy(() -> jdbc.update("update skill_score_formulas set expression = 'x' where public_id = ?",
                active)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("delete from skill_score_formulas where public_id = ?", active))
                .isInstanceOf(DataIntegrityViolationException.class);
        UUID draft = newDraft(staff).getPublicId();
        assertThatThrownBy(() -> jdbc.update("update skill_score_formulas set status = 'ACTIVE' where public_id = ?",
                draft)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void staleConfirmationSelfApprovalAndInvalidBlocksAreRefused() {
        CurrentUser author = new CurrentUser(UUID.randomUUID(), null, List.of("ACADEMIC_MANAGER"));
        SkillFormulaVersion draft = newDraft(author);
        UUID id = draft.getPublicId();

        assertThatThrownBy(() -> drafts.updateDraft(id,
                change(List.of(variable("avg")), ScoreRounding.HALF_UP, draft.getLockVersion()), author)).hasMessage(FormulaConstants.FORMULA_INVALID);
        assertThatThrownBy(() -> drafts.updateDraft(id,
                change(FLAT, ScoreRounding.HALF_UP, draft.getLockVersion() + 1), author)).hasMessage(FormulaConstants.VERSION_CONCURRENT_CHANGE);
        long submitted = approvals.submit(id, author).getLockVersion();
        UUID active = active().getPublicId();
        assertThatThrownBy(() -> approvals.activate(id, active, submitted, author))
                .hasMessage(FormulaConstants.SELF_APPROVAL_FORBIDDEN);
        assertThatThrownBy(() -> approvals.activate(id, UUID.randomUUID(), submitted, manager))
                .hasMessage(FormulaConstants.VERSION_CONCURRENT_CHANGE);
        // The approver read an older copy of the candidate.
        assertThatThrownBy(() -> approvals.activate(id, active, submitted - 1, manager))
                .hasMessage(FormulaConstants.VERSION_CONCURRENT_CHANGE);
        assertThat(statusOf(id)).isEqualTo("PENDING");
        assertThat(statusOf(active)).isEqualTo("ACTIVE");
    }

    @Test
    void aRejectedVersionReturnsToDraftWhenEditedAndActiveOnesCannotBeEdited() {
        UUID id = newDraft(staff).getPublicId();
        approvals.submit(id, staff);

        assertThatThrownBy(() -> approvals.reject(id, staff)).isInstanceOf(RuntimeException.class);
        SkillFormulaVersion rejected = approvals.reject(id, manager);
        assertThat(rejected.getStatus()).isEqualTo(Status.REJECTED);
        SkillFormulaVersion revised = drafts.updateDraft(id,
                change(FLAT, ScoreRounding.HALF_UP, rejected.getLockVersion()), staff);
        assertThat(revised.getStatus()).isEqualTo(Status.DRAFT);

        SkillFormulaVersion active = active();
        assertThatThrownBy(() -> drafts.updateDraft(active.getPublicId(),
                change(FLAT, ScoreRounding.HALF_UP, active.getLockVersion()), staff)).hasMessage(FormulaConstants.VERSION_IMMUTABLE);
    }

    @Test
    void aDiscardedDraftDisappearsAndItsNumberIsNotReused() {
        SkillFormulaVersion draft = newDraft(staff);
        drafts.discard(draft.getPublicId(), staff);

        assertThat(versions.findByPublicId(draft.getPublicId())).isEmpty();
        assertThat(newDraft(staff).getVersionNo()).isEqualTo(draft.getVersionNo() + 1);

        UUID pending = pendingDraft();
        assertThatThrownBy(() -> drafts.discard(pending, staff))
                .hasMessage(FormulaConstants.VERSION_STATUS_INVALID);
        assertThatThrownBy(() -> drafts.discard(active().getPublicId(), manager))
                .hasMessage(FormulaConstants.VERSION_IMMUTABLE);
    }

    @Test
    void ofTwoActivationsAtOnceExactlyOneWins() throws Exception {
        UUID first = pendingDraft();
        UUID second = pendingDraft();
        UUID active = active().getPublicId();
        long firstLock = versions.findByPublicId(first).orElseThrow().getLockVersion();
        long secondLock = versions.findByPublicId(second).orElseThrow().getLockVersion();
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<String>> outcomes = Stream.of(first, second).map(id -> pool.submit(() -> {
                start.await();
                try {
                    approvals.activate(id, active, id.equals(first) ? firstLock : secondLock, manager);
                    return "activated";
                } catch (SkillFormulaException refused) {
                    return refused.getMessage();
                }
            })).toList();
            start.countDown();

            assertThat(List.of(outcomes.get(0).get(30, TimeUnit.SECONDS), outcomes.get(1).get(30, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("activated", FormulaConstants.VERSION_CONCURRENT_CHANGE);
        }
        assertThat(jdbc.queryForObject("select count(*) from skill_score_formulas where status = 'ACTIVE'",
                Integer.class)).isOne();
    }

    private static SkillFormulaVersion newDraft(CurrentUser caller) {
        return drafts.createDraft(new FormulaCreateRequest("Draft", FLAT, ScoreRounding.HALF_UP), caller);
    }

    private static FormulaUpdateRequest change(List<FormulaBlock> blocks, ScoreRounding rounding, long lockVersion) {
        return new FormulaUpdateRequest("Changed", blocks, rounding, lockVersion);
    }

    private UUID pendingDraft() {
        UUID id = newDraft(staff).getPublicId();
        approvals.submit(id, staff);
        return id;
    }

    private static SkillFormulaVersion active() {
        return versions.findByStatus(Status.ACTIVE).orElseThrow();
    }

    private static String statusOf(UUID publicId) {
        return jdbc.queryForObject("select status from skill_score_formulas where public_id = ?", String.class,
                publicId);
    }
}
