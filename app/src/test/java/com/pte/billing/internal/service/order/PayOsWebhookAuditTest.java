package com.pte.billing.internal.service.order;

import com.pte.billing.domain.Order;
import com.pte.billing.domain.ServicePlan;
import com.pte.billing.domain.enums.ActivationSource;
import com.pte.billing.domain.enums.OrderStatus;
import com.pte.billing.domain.enums.PlanStatus;
import com.pte.billing.domain.enums.PlanType;
import com.pte.billing.internal.constant.BillingConstants;
import com.pte.billing.internal.dto.response.SubscriptionActivationResponse;
import com.pte.billing.internal.exception.SubscriptionActivationException;
import com.pte.billing.internal.exception.order.PaymentWebhookException;
import com.pte.billing.internal.repository.OrderRepository;
import com.pte.billing.internal.repository.ServicePlanRepository;
import com.pte.billing.internal.service.subscription.SubscriptionActivationService;
import com.pte.billing.internal.vendor.payos.PayOsClient;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-09 / NFR-06 (phase 07): a PayOS notification that changes an order to PAID writes exactly one audit row under
 * the SYSTEM actor (no human is signed in on a webhook). A payment that arrives after the order was closed
 * (EXPIRED or CANCELLED) is audited as ORDER_PAID_AFTER_CLOSE because money was received and needs reconciliation.
 *
 * <p>Expected new symbols: {@code PayOsWebhookService} constructor
 * {@code (JsonMapper, PayOsClient, OrderRepository, ServicePlanRepository, SubscriptionActivationService,
 * ApplicationEventPublisher, AuditLogService, Clock)}; {@code BillingConstants.SYSTEM_ACTOR_USER_ID} (UUID),
 * {@code BillingConstants.AUDIT_ORDER_PAID}, {@code BillingConstants.AUDIT_ORDER_PAID_AFTER_CLOSE}. The audit uses the
 * five-argument {@code AuditLogService.record(caller, aggregateType, aggregateId, action, summary)} with aggregate
 * {@code BillingConstants.ORDER_AGGREGATE}, the order public id as aggregate id, and a caller of role SYSTEM in the
 * order's tenant. The summary never carries the raw payload or signature. A replay of a late payment (the order
 * already holds a processed receipt) writes no second row.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PayOsWebhookAuditTest {

    private static final long ORDER_CODE = 1_000_000_077L;
    private static final String SECRET_MARKER = "raw-signature-do-not-log";

    @Mock
    private PayOsClient payOsClient;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private ServicePlanRepository planRepository;
    @Mock
    private SubscriptionActivationService subscriptionActivationService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private AuditLogService auditLogService;

    private PayOsWebhookService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID planId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new PayOsWebhookService(JsonMapper.builder().build(), payOsClient, orderRepository, planRepository,
                subscriptionActivationService, eventPublisher, auditLogService, com.pte.TestClocks.fixed());
        when(payOsClient.verifyWebhookSignature(any(JsonNode.class), eq(SECRET_MARKER))).thenReturn(true);
    }

    private Order pendingOrder() {
        Order order = Order.pending(tenantId, planId, ORDER_CODE, new BigDecimal("50000.00"), "VND");
        order.setPublicId(UUID.randomUUID());
        when(orderRepository.findByOrderCodeForUpdate(ORDER_CODE)).thenReturn(Optional.of(order));
        return order;
    }

    private ServicePlan activePlan() {
        ServicePlan plan = new ServicePlan();
        plan.setPublicId(planId);
        plan.setName("Exam");
        plan.setType(PlanType.EXAM_PACKAGE);
        plan.setPrice(new BigDecimal("50000.00"));
        plan.setCurrency("VND");
        plan.setDurationDays(30);
        plan.setMaxStudentsPerSession(25);
        plan.setStatus(PlanStatus.ACTIVE);
        when(planRepository.findByPublicId(planId)).thenReturn(Optional.of(plan));
        return plan;
    }

    private void activationSucceeds(ServicePlan plan) {
        when(subscriptionActivationService.activate(tenantId, plan, ActivationSource.PAYMENT))
                .thenReturn(SubscriptionActivationResponse.fromSubscription(tenantId, planId, "PTE-EXAM-2026-ABC123",
                        com.pte.TestClocks.fixed().instant(), com.pte.TestClocks.fixed().instant().plusSeconds(3600), 25, "ACTIVE",
                        ActivationSource.PAYMENT.name()));
    }

    private String payload(String amount) {
        return """
                {"code":"00","desc":"success","success":true,
                 "data":{"orderCode":%d,"amount":%s,"currency":"VND","code":"00","desc":"ok"},
                 "signature":"%s"}
                """.formatted(ORDER_CODE, amount, SECRET_MARKER);
    }

    private void assertSystemAudit(Order order, String expectedAction) {
        ArgumentCaptor<CurrentUser> caller = ArgumentCaptor.forClass(CurrentUser.class);
        ArgumentCaptor<String> summary = ArgumentCaptor.forClass(String.class);
        verify(auditLogService, times(1)).record(caller.capture(), eq(BillingConstants.ORDER_AGGREGATE),
                eq(order.getPublicId().toString()), eq(expectedAction), summary.capture());
        assertThat(caller.getValue().userId()).isEqualTo(BillingConstants.SYSTEM_ACTOR_USER_ID);
        assertThat(caller.getValue().tenantId()).isEqualTo(tenantId);
        assertThat(caller.getValue().roles()).contains("SYSTEM");
        assertThat(summary.getValue()).isNotBlank()
                .doesNotContain(SECRET_MARKER).doesNotContain("signature").doesNotContain("\"orderCode\"");
    }

    @Test
    void aPaidWebhookWritesOneSystemAuditRow() {
        Order order = pendingOrder();
        activationSucceeds(activePlan());

        service.handle(payload("50000"));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
        assertSystemAudit(order, BillingConstants.AUDIT_ORDER_PAID);
    }

    @Test
    void replayingTheSameWebhookDoesNotWriteASecondRow() {
        Order order = pendingOrder();
        activationSucceeds(activePlan());

        service.handle(payload("50000"));
        service.handle(payload("50000"));

        assertSystemAudit(order, BillingConstants.AUDIT_ORDER_PAID);
        verify(auditLogService, times(1)).record(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void aPaidOrderWhosePlanCannotBeActivatedIsStillAuditedBecauseTheStatusCommits() {
        Order order = pendingOrder();
        ServicePlan plan = activePlan();
        plan.setStatus(PlanStatus.ARCHIVED);

        service.handle(payload("50000"));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PAID);
        assertSystemAudit(order, BillingConstants.AUDIT_ORDER_PAID);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"EXPIRED", "CANCELLED"})
    void aPaymentAfterTheOrderWasClosedIsAuditedAsPaidAfterClose(OrderStatus closed) {
        Order order = pendingOrder();
        if (closed == OrderStatus.EXPIRED) {
            order.expire();
        } else {
            order.cancel();
        }

        service.handle(payload("50000"));

        assertThat(order.getStatus()).isEqualTo(closed);
        assertSystemAudit(order, BillingConstants.AUDIT_ORDER_PAID_AFTER_CLOSE);
        verify(subscriptionActivationService, never()).activate(any(), any(), any());
    }

    @Test
    void replayOfAnAlreadyAcknowledgedLatePaymentDoesNotWriteAnotherRow() {
        Order order = pendingOrder();
        order.expire();
        order.receivePayment("{\"earlier\":true}", Instant.parse("2026-11-20T00:00:00Z")).markProcessed();

        service.handle(payload("50000"));

        verify(auditLogService, never()).record(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void anAmountMismatchRejectsTheWebhookAndWritesNoAuditRow() {
        pendingOrder();
        activePlan();

        assertThatThrownBy(() -> service.handle(payload("1"))).isInstanceOf(PaymentWebhookException.class);

        verify(auditLogService, never()).record(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void anInvalidSignatureWritesNoAuditRow() {
        pendingOrder();
        when(payOsClient.verifyWebhookSignature(any(JsonNode.class), eq(SECRET_MARKER))).thenReturn(false);

        assertThatThrownBy(() -> service.handle(payload("50000"))).isInstanceOf(PaymentWebhookException.class);

        verify(auditLogService, never()).record(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void aSystemFailureWhileActivatingRollsBackAndWritesNoAuditRow() {
        pendingOrder();
        ServicePlan plan = activePlan();
        when(subscriptionActivationService.activate(tenantId, plan, ActivationSource.PAYMENT)).thenThrow(
                new SubscriptionActivationException(HttpStatus.INTERNAL_SERVER_ERROR,
                        BillingConstants.LICENSE_KEY_GENERATION_FAILED));

        assertThatThrownBy(() -> service.handle(payload("50000")))
                .isInstanceOf(SubscriptionActivationException.class);

        verify(auditLogService, never()).record(any(), anyString(), anyString(), anyString(), anyString());
    }
}
