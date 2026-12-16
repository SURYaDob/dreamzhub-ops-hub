package com.dreamzhub.ops.dto;

import com.dreamzhub.ops.model.SupportTicket;

import java.time.LocalDateTime;

public record TicketSummaryResponse(
        Long id,
        String ticketNumber,
        String subject,
        String customerName,
        String priority,
        String status,
        String assignedToName,
        int messageCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static TicketSummaryResponse from(SupportTicket ticket) {
        return new TicketSummaryResponse(
                ticket.getId(),
                ticket.getTicketNumber(),
                ticket.getSubject(),
                ticket.getCustomer().getName(),
                ticket.getPriority().name(),
                ticket.getStatus().name(),
                ticket.getAssignedTo() == null ? null : ticket.getAssignedTo().getName(),
                ticket.getMessages().size(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt());
    }
}
