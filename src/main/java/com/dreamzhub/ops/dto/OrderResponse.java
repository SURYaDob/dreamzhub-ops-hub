package com.dreamzhub.ops.dto;

import com.dreamzhub.ops.model.Order;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderResponse(
        Long id,
        String orderNumber,
        Long customerId,
        String customerName,
        String customerPhone,
        String customerEmail,
        String customerCity,
        String customerAddress,
        String status,
        String paymentMethod,
        String paymentStatus,
        BigDecimal subtotal,
        BigDecimal shippingFee,
        BigDecimal totalAmount,
        BigDecimal codAmount,
        String courier,
        String trackingNumber,
        String notes,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime packedAt,
        LocalDateTime shippedAt,
        LocalDateTime deliveredAt,
        LocalDateTime cancelledAt,
        List<OrderItemResponse> items) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getCustomer().getId(),
                order.getCustomer().getName(),
                order.getCustomer().getPhone(),
                order.getCustomer().getEmail(),
                order.getCustomer().getCity(),
                order.getCustomer().getAddress(),
                order.getStatus().name(),
                order.getPaymentMethod().name(),
                order.getPaymentStatus().name(),
                order.getSubtotal(),
                order.getShippingFee(),
                order.getTotalAmount(),
                order.getCodAmount(),
                order.getCourier(),
                order.getTrackingNumber(),
                order.getNotes(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                order.getPackedAt(),
                order.getShippedAt(),
                order.getDeliveredAt(),
                order.getCancelledAt(),
                order.getItems().stream().map(OrderItemResponse::from).toList());
    }
}
