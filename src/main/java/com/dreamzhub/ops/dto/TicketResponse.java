package com.dreamzhub.ops.dto;

import com.dreamzhub.ops.model.SupportTicket;

import java.time.LocalDateTime;
import java.util.List;

public record TicketResponse(
        Long id,
        String ticketNumber,
        Long customerId,
        String customerName,
        String customerPhone,
        String customerEmail,
        Long orderId,
        String orderNumber,
        String subject,
        String description,
        String priority,
        String status,
        Long assignedToId,
        String assignedToName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime resolvedAt,
        List<TicketMessageResponse> messages) {

    public static TicketResponse from(SupportTicket ticket) {
        return new TicketResponse(
                ticket.getId(),
                ticket.getTicketNumber(),
                ticket.getCustomer().getId(),
                ticket.getCustomer().getName(),
                ticket.getCustomer().getPhone(),
                ticket.getCustomer().getEmail(),
                ticket.getOrder() == null ? null : ticket.getOrder().getId(),
                ticket.getOrder() == null ? null : ticket.getOrder().getOrderNumber(),
                ticket.getSubject(),
                ticket.getDescription(),
                ticket.getPriority().name(),
                ticket.getStatus().name(),
                ticket.getAssignedTo() == null ? null : ticket.getAssignedTo().getId(),
                ticket.getAssignedTo() == null ? null : ticket.getAssignedTo().getName(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt(),
                ticket.getResolvedAt(),
                ticket.getMessages().stream().map(TicketMessageResponse::from).toList());
    }
}
