package com.pte.billing.internal.service.order;

import com.pte.billing.domain.Order;
import com.pte.billing.domain.enums.OrderStatus;
import com.pte.billing.internal.exception.order.OrderException;
import com.pte.billing.internal.exception.order.PayOsException;
import com.pte.billing.internal.repository.OrderRepository;
import com.pte.billing.internal.repository.ServicePlanRepository;
import com.pte.billing.internal.vendor.payos.PayOsClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-13: a Host cancels a PENDING order of its own tenant. Expected new method
 * {@code OrderService.cancelOrder(UUID orderPublicId, UUID tenantId)} (returns the OrderResponse); exposed as
 * {@code PATCH /api/v1/orders/{publicId}/status} with {@code {"action":"CANCEL"}} for HOST_ADMIN. Errors:
 * 404 ORDER_NOT_FOUND (also for another tenant's order), 409 ORDER_NOT_CANCELLABLE (not PENDING).
 * Cancelling a PENDING order frees the {@code ux_orders_pending_tenant_plan} slot because the index only covers
 * status PENDING, so the persisted status must change to CANCELLED (through cancelIfPending).
 */
@ExtendWith(MockitoExtension.class)
class OrderServiceCancelTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private ServicePlanRepository planRepository;
    @Mock
    private OrderPersistenceService orderPersistenceService;
    @Mock
    private PayOsClient payOsClient;

    private OrderService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new OrderService(orderRepository, planRepository, orderPersistenceService, payOsClient, null, null);
    }

    private Order order(OrderStatus status, boolean withLink) {
        Order order = Order.pending(tenantId, UUID.randomUUID(), 1_000_000_030L, new BigDecimal("50000.00"), "VND");
        order.setPublicId(orderId);
        if (withLink) {
            order.attachPaymentLink("https://pay.payos.vn/web/test");
        }
        if (status == OrderStatus.CANCELLED) {
            order.cancel();
        } else if (status == OrderStatus.EXPIRED) {
            order.expire();
        } else if (status == OrderStatus.PAID) {
            order.markPaid(java.time.Instant.parse("2026-11-28T00:00:00Z"));
        }
        return order;
    }

    @Test
    void aPendingOrderOfTheCallersTenantIsCancelledAtPayOsAndLocally() {
        Order pending = order(OrderStatus.PENDING, true);
        when(orderRepository.findByPublicIdAndTenantIdAndDeletedFalse(orderId, tenantId))
                .thenReturn(Optional.of(pending));
        when(orderPersistenceService.cancelIfPending(orderId)).thenReturn(true);

        service.cancelOrder(orderId, tenantId);

        verify(payOsClient).cancelPaymentLink(pending.getOrderCode());
        verify(orderPersistenceService).cancelIfPending(orderId);
    }

    @Test
    void aPendingOrderWithoutAPaymentLinkIsCancelledWithoutCallingPayOs() {
        when(orderRepository.findByPublicIdAndTenantIdAndDeletedFalse(orderId, tenantId))
                .thenReturn(Optional.of(order(OrderStatus.PENDING, false)));
        when(orderPersistenceService.cancelIfPending(orderId)).thenReturn(true);

        service.cancelOrder(orderId, tenantId);

        verify(payOsClient, never()).cancelPaymentLink(any());
        verify(orderPersistenceService).cancelIfPending(orderId);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"PAID", "EXPIRED", "CANCELLED"})
    void anOrderThatIsNotPendingCannotBeCancelled(OrderStatus status) {
        when(orderRepository.findByPublicIdAndTenantIdAndDeletedFalse(orderId, tenantId))
                .thenReturn(Optional.of(order(status, true)));

        assertThatThrownBy(() -> service.cancelOrder(orderId, tenantId))
                .isInstanceOfSatisfying(OrderException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("ORDER_NOT_CANCELLABLE");
                });

        verify(payOsClient, never()).cancelPaymentLink(any());
        verify(orderPersistenceService, never()).cancelIfPending(any());
    }

    @Test
    void anotherTenantsOrderLooksLikeItDoesNotExist() {
        UUID otherTenant = UUID.randomUUID();
        when(orderRepository.findByPublicIdAndTenantIdAndDeletedFalse(orderId, otherTenant))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancelOrder(orderId, otherTenant))
                .isInstanceOfSatisfying(OrderException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getCode()).isEqualTo("ORDER_NOT_FOUND");
                });

        verify(payOsClient, never()).cancelPaymentLink(any());
        verify(orderPersistenceService, never()).cancelIfPending(any());
    }

    @Test
    void whenPayOsCannotCancelTheLinkTheOrderStaysPending() {
        Order pending = order(OrderStatus.PENDING, true);
        when(orderRepository.findByPublicIdAndTenantIdAndDeletedFalse(orderId, tenantId))
                .thenReturn(Optional.of(pending));
        doThrow(new PayOsException("PAYOS_CANCELLATION_FAILED")).when(payOsClient)
                .cancelPaymentLink(pending.getOrderCode());

        assertThatThrownBy(() -> service.cancelOrder(orderId, tenantId)).isInstanceOf(PayOsException.class);

        verify(orderPersistenceService, never()).cancelIfPending(any());
    }

    @Test
    void aRaceThatLostToAWebhookReportsNotCancellable() {
        when(orderRepository.findByPublicIdAndTenantIdAndDeletedFalse(orderId, tenantId))
                .thenReturn(Optional.of(order(OrderStatus.PENDING, true)));
        when(orderPersistenceService.cancelIfPending(orderId)).thenReturn(false);

        assertThatThrownBy(() -> service.cancelOrder(orderId, tenantId))
                .isInstanceOfSatisfying(OrderException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getCode()).isEqualTo("ORDER_NOT_CANCELLABLE");
                });
    }
}
