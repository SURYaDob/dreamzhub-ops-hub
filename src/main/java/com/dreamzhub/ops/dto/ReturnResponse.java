package com.dreamzhub.ops.dto;

import com.dreamzhub.ops.model.ReturnRequest;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ReturnResponse(
        Long id,
        String returnNumber,
        Long orderId,
        String orderNumber,
        String customerName,
        String customerPhone,
        String reason,
        String status,
        BigDecimal refundAmount,
        String note,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static ReturnResponse from(ReturnRequest request) {
        return new ReturnResponse(
                request.getId(),
                request.getReturnNumber(),
                request.getOrder().getId(),
                request.getOrder().getOrderNumber(),
                request.getOrder().getCustomer().getName(),
                request.getOrder().getCustomer().getPhone(),
                request.getReason(),
                request.getStatus().name(),
                request.getRefundAmount(),
                request.getNote(),
                request.getCreatedAt(),
                request.getUpdatedAt());
    }
}
