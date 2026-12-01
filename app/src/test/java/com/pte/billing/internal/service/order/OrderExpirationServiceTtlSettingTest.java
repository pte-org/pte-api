package com.pte.billing.internal.service.order;

import com.pte.TestClocks;
import com.pte.billing.BillingSettingsService;
import com.pte.billing.domain.Order;
import com.pte.billing.domain.enums.OrderStatus;
import com.pte.billing.internal.repository.OrderRepository;
import com.pte.billing.internal.vendor.payos.PayOsClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FR-13: the pending-order lifetime is a platform setting in MINUTES (default 1440 = the old 24 hours). The expiry
 * service reads it through {@link BillingSettingsService#pendingOrderTtlMinutes(int)} (argument = fallback minutes
 * derived from the old {@code billing.order.pending-ttl-hours} property) on every sweep.
 *
 * <p>Expected new constructor:
 * {@code OrderExpirationService(OrderRepository, OrderPersistenceService, PayOsClient, BillingSettingsService,
 * int fallbackTtlHours, Clock)}.
 */
@ExtendWith(MockitoExtension.class)
class OrderExpirationServiceTtlSettingTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderPersistenceService orderPersistenceService;
    @Mock
    private PayOsClient payOsClient;
    @Mock
    private BillingSettingsService billingSettingsService;

    private OrderExpirationService service;

    @BeforeEach
    void setUp() {
        service = new OrderExpirationService(orderRepository, orderPersistenceService, payOsClient,
                billingSettingsService, 24, TestClocks.fixed());
    }

    @Test
    void theSweepCutoffIsNowMinusTheTtlSettingInMinutes() {
        when(billingSettingsService.pendingOrderTtlMinutes(1440)).thenReturn(2);
        when(orderRepository.findByStatusAndDeletedFalseAndCreatedAtLessThanEqual(
                any(OrderStatus.class), any(Instant.class))).thenReturn(List.of());

        service.expireDueOrders();

        ArgumentCaptor<Instant> cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(orderRepository).findByStatusAndDeletedFalseAndCreatedAtLessThanEqual(
                eq(OrderStatus.PENDING), cutoff.capture());
        assertThat(cutoff.getValue()).isEqualTo(TestClocks.fixed().instant().minus(Duration.ofMinutes(2)));
    }

    @Test
    void aTwoMinuteTtlExpiresAnOrderOlderThanTwoMinutes() {
        UUID publicId = UUID.randomUUID();
        Order order = Order.pending(UUID.randomUUID(), UUID.randomUUID(), 1_000_000_020L,
                new BigDecimal("50000.00"), "VND");
        order.setPublicId(publicId);
        order.setCreatedAt(TestClocks.fixed().instant().minusSeconds(180));
        when(billingSettingsService.pendingOrderTtlMinutes(anyInt())).thenReturn(2);
        when(orderRepository.findByStatusAndDeletedFalseAndCreatedAtLessThanEqual(
                any(OrderStatus.class), any(Instant.class))).thenReturn(List.of(order));
        when(orderPersistenceService.expireIfPending(publicId)).thenReturn(true);

        assertThat(service.expireDueOrders()).isEqualTo(1);
    }

    @Test
    void theDeploymentPropertyIsTheFallbackWhenTheSettingIsMissing() {
        // 24 hours from billing.order.pending-ttl-hours -> 1440 minutes handed to the settings service as fallback.
        when(billingSettingsService.pendingOrderTtlMinutes(1440)).thenReturn(1440);
        when(orderRepository.findByStatusAndDeletedFalseAndCreatedAtLessThanEqual(
                any(OrderStatus.class), any(Instant.class))).thenReturn(List.of());

        service.expireDueOrders();

        verify(billingSettingsService).pendingOrderTtlMinutes(1440);
    }
}
