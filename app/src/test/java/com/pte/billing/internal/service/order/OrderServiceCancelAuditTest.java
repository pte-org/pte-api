package com.pte.billing.internal.service.order;

import com.pte.billing.domain.Order;
import com.pte.billing.domain.enums.OrderStatus;
import com.pte.billing.internal.constant.BillingConstants;
import com.pte.billing.internal.exception.order.OrderException;
import com.pte.billing.internal.exception.order.PayOsException;
import com.pte.billing.internal.repository.OrderRepository;
import com.pte.billing.internal.repository.ServicePlanRepository;
import com.pte.billing.internal.vendor.payos.PayOsClient;
import com.pte.shared.audit.AuditLogService;
import com.pte.shared.security.CurrentUser;
import com.pte.tenancy.TenancyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-13 / FR-09 (phase 07): a Host cancelling a PENDING order leaves an audit row naming the Host.
 *
 * <p>Expected new symbols: overload {@code OrderService.cancelOrder(UUID orderPublicId, UUID tenantId,
 * CurrentUser caller)} (the controller must call it; the two-argument form may be removed or delegate without
 * auditing) and {@code BillingConstants.AUDIT_ORDER_CANCELLED}. Audit: five-argument
 * {@code AuditLogService.record(caller, ORDER_AGGREGATE, orderPublicId, AUDIT_ORDER_CANCELLED, summary)}, written only
 * after the local order is cancelled.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OrderServiceCancelAuditTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private ServicePlanRepository planRepository;
    @Mock
    private OrderPersistenceService orderPersistenceService;
    @Mock
    private PayOsClient payOsClient;
    @Mock
    private AuditLogService auditLogService;
    @Mock
    private TenancyService tenancyService;

    private OrderService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private final CurrentUser host = new CurrentUser(UUID.randomUUID(), tenantId, List.of("HOST_ADMIN"));

    @BeforeEach
    void setUp() {
        service = new OrderService(orderRepository, planRepository, orderPersistenceService, payOsClient,
                auditLogService, tenancyService);
    }

    private Order order(OrderStatus status, boolean withLink) {
        Order order = Order.pending(tenantId, UUID.randomUUID(), 1_000_000_031L, new BigDecimal("50000.00"), "VND");
        order.setPublicId(orderId);
        if (withLink) {
            order.attachPaymentLink("https://pay.payos.vn/web/test");
        }
        if (status == OrderStatus.PAID) {
            order.markPaid(java.time.Instant.parse("2026-11-28T00:00:00Z"));
        }
        when(orderRepository.findByPublicIdAndTenantIdAndDeletedFalse(orderId, tenantId))
                .thenReturn(Optional.of(order));
        return order;
    }

    @Test
    void aCancelledOrderWritesOneAuditRowForTheHost() {
        order(OrderStatus.PENDING, true);
        when(orderPersistenceService.cancelIfPending(orderId)).thenReturn(true);

        service.cancelOrder(orderId, tenantId, host);

        ArgumentCaptor<String> summary = ArgumentCaptor.forClass(String.class);
        verify(auditLogService).record(eq(host), eq(BillingConstants.ORDER_AGGREGATE), eq(orderId.toString()),
                eq(BillingConstants.AUDIT_ORDER_CANCELLED), summary.capture());
        assertThat(summary.getValue()).isNotBlank().doesNotContain("pay.payos.vn");
    }

    @Test
    void anOrderThatIsNotPendingWritesNoAuditRow() {
        order(OrderStatus.PAID, false);

        assertThatThrownBy(() -> service.cancelOrder(orderId, tenantId, host)).isInstanceOf(OrderException.class);

        verify(auditLogService, never()).record(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void anOrderOfAnotherTenantWritesNoAuditRow() {
        UUID otherTenant = UUID.randomUUID();
        when(orderRepository.findByPublicIdAndTenantIdAndDeletedFalse(orderId, otherTenant))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancelOrder(orderId, otherTenant,
                new CurrentUser(UUID.randomUUID(), otherTenant, List.of("HOST_ADMIN"))))
                .isInstanceOf(OrderException.class);

        verify(auditLogService, never()).record(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void aPayOsFailureKeepsTheOrderPendingAndWritesNoAuditRow() {
        Order pending = order(OrderStatus.PENDING, true);
        doThrow(new PayOsException("PAYOS_ERROR")).when(payOsClient).cancelPaymentLink(pending.getOrderCode());

        assertThatThrownBy(() -> service.cancelOrder(orderId, tenantId, host)).isInstanceOf(PayOsException.class);

        verify(auditLogService, never()).record(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void aLostRaceAgainstTheExpirySweeperWritesNoAuditRow() {
        order(OrderStatus.PENDING, false);
        when(orderPersistenceService.cancelIfPending(orderId)).thenReturn(false);

        assertThatThrownBy(() -> service.cancelOrder(orderId, tenantId, host)).isInstanceOf(OrderException.class);

        verify(auditLogService, never()).record(any(), anyString(), anyString(), anyString(), anyString());
    }
}
