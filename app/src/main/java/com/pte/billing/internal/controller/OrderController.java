package com.pte.billing.internal.controller;

import com.pte.billing.domain.enums.OrderStatus;
import com.pte.billing.internal.dto.request.CreateOrderRequest;
import com.pte.billing.internal.dto.response.OrderResponse;
import com.pte.billing.internal.service.order.OrderService;
import com.pte.shared.security.CurrentUser;
import com.pte.shared.security.CurrentUserContext;
import com.pte.shared.web.ApiResponse;
import com.pte.shared.web.PagedResult;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

/** Tenant-owned PayOS order creation and history endpoints. */
@RestController
@RequestMapping("/api/v1/orders")
@PreAuthorize("hasRole('HOST_ADMIN')")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<OrderResponse>> create(@Valid @RequestBody CreateOrderRequest request) {
        CurrentUser caller = CurrentUserContext.required();
        OrderResponse response = orderService.createOrder(caller.tenantId(), request.planId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    @GetMapping
    public ApiResponse<PagedResult<OrderResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        CurrentUser caller = CurrentUserContext.required();
        return ApiResponse.success(orderService.listOrders(caller.tenantId(), search, status,
                createdFrom, createdTo, page, size));
    }

    @GetMapping("/{publicId}")
    public ApiResponse<OrderResponse> get(@PathVariable UUID publicId) {
        CurrentUser caller = CurrentUserContext.required();
        return ApiResponse.success(orderService.getOrder(publicId, caller.tenantId()));
    }

    @PatchMapping("/{publicId}/status")
    public ApiResponse<OrderResponse> updateStatus(@PathVariable UUID publicId,
            @Valid @RequestBody OrderStatusUpdateRequest request) {
        CurrentUser caller = CurrentUserContext.required();
        if ("CANCEL".equals(request.action())) {
            return ApiResponse.success(orderService.cancelOrder(publicId, caller.tenantId(), caller));
        }
        throw new IllegalArgumentException("Unsupported action: " + request.action());
    }

    public record OrderStatusUpdateRequest(String action) {
    }
}
