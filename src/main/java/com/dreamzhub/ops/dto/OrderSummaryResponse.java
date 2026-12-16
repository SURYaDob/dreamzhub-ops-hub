package com.dreamzhub.ops.dto;

import com.dreamzhub.ops.model.Order;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record OrderSummaryResponse(
        Long id,
        String orderNumber,
        String customerName,
        String customerCity,
        String status,
        String paymentMethod,
        String paymentStatus,
        BigDecimal totalAmount,
        BigDecimal codAmount,
        int itemCount,
        LocalDateTime createdAt) {

    public static OrderSummaryResponse from(Order order) {
        int count = order.getItems().stream().mapToInt(item -> item.getQuantity()).sum();
        return new OrderSummaryResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getCustomer().getName(),
                order.getCustomer().getCity(),
                order.getStatus().name(),
                order.getPaymentMethod().name(),
                order.getPaymentStatus().name(),
                order.getTotalAmount(),
                order.getCodAmount(),
                count,
                order.getCreatedAt());
    }
}
