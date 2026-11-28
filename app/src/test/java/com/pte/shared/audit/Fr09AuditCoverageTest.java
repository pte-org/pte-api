package com.pte.shared.audit;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * NFR-06 (phase 07): 100% of the FR-09 actions are audited. This is the structural safety net next to the behavioural
 * tests in each module: every class that owns an FR-09 action must hold the shared audit writer, so a new owner of
 * one of these actions that forgets the dependency fails here. The behavioural contract (one row, only on commit, no
 * secrets) is asserted by the per-module tests listed beside each entry.
 *
 * <p>Redeem and revoke are owned by the package-private {@code LicenseCodeRedeemer} / {@code LicenseCodeRevoker}; the
 * Student and staff import by {@code UserAccountProvisioner} / {@code StaffBulkProvisioner}. Score source choice uses
 * {@link AuditLogChangeWriter} (state-carrying rows, already present); every other owner uses {@link AuditLogService}.
 */
class Fr09AuditCoverageTest {

    private static final Map<String, Class<?>> OWNERS = new LinkedHashMap<>();

    static {
        // payment PAID + paid after close (PayOsWebhookAuditTest), Host cancel (OrderServiceCancelAuditTest)
        OWNERS.put("com.pte.billing.internal.service.order.PayOsWebhookService", AuditLogService.class);
        OWNERS.put("com.pte.billing.internal.service.order.OrderService", AuditLogService.class);
        // license issue, grant, reveal exist; redeem and revoke (LicenseCodeAuditTest)
        OWNERS.put("com.pte.billing.internal.service.license.LicenseCodeIssuer", AuditLogService.class);
        OWNERS.put("com.pte.billing.internal.service.license.LicenseGrantService", AuditLogService.class);
        OWNERS.put("com.pte.billing.internal.service.license.LicenseCodeService", AuditLogService.class);
        OWNERS.put("com.pte.billing.internal.service.license.LicenseCodeRedeemer", AuditLogService.class);
        OWNERS.put("com.pte.billing.internal.service.license.LicenseCodeRevoker", AuditLogService.class);
        // platform setting change incl. AI switches (PlatformSettingServiceAiSwitchTest)
        OWNERS.put("com.pte.billing.internal.service.PlatformSettingService", AuditLogService.class);
        // student/staff import and single create (UserServiceAuditTest; reactivate is covered there behaviourally)
        OWNERS.put("com.pte.identity.internal.service.user.UserAccountProvisioner", AuditLogService.class);
        OWNERS.put("com.pte.identity.internal.service.user.StaffBulkProvisioner", AuditLogService.class);
        // rubric submit/reject/activate (RubricAuditLogTest)
        OWNERS.put("com.pte.scoring.internal.rubric.service.RubricVersionCommandService", AuditLogService.class);
        OWNERS.put("com.pte.scoring.internal.rubric.workflow.RubricActivationWorkflow", AuditLogService.class);
        // score source choice (ScoreSourceSelectionServiceTest) and result publication (ReportPublishAuditTest)
        OWNERS.put("com.pte.scoring.internal.service.selection.ScoreSourceSelectionService",
                AuditLogChangeWriter.class);
        OWNERS.put("com.pte.reporting.internal.service.ReportPublishService", AuditLogService.class);
    }

    @TestFactory
    Stream<DynamicTest> everyFr09ActionOwnerHoldsTheSharedAuditWriter() {
        return OWNERS.entrySet().stream().map(entry -> DynamicTest.dynamicTest(
                entry.getKey().substring(entry.getKey().lastIndexOf('.') + 1), () -> {
                    Class<?> owner = Class.forName(entry.getKey());
                    assertThat(Arrays.stream(owner.getDeclaredFields()).map(Field::getType))
                            .as("%s must hold a %s to audit its FR-09 action", owner.getSimpleName(),
                                    entry.getValue().getSimpleName())
                            .contains(entry.getValue());
                }));
    }
}
