package com.dreamzhub.ops.dto;

import com.dreamzhub.ops.model.TicketMessage;

import java.time.LocalDateTime;

public record TicketMessageResponse(
        Long id,
        String authorName,
        String authorEmail,
        String authorRole,
        String body,
        LocalDateTime createdAt) {

    public static TicketMessageResponse from(TicketMessage message) {
        return new TicketMessageResponse(
                message.getId(),
                message.getAuthorName(),
                message.getAuthorEmail(),
                message.getAuthorRole(),
                message.getBody(),
                message.getCreatedAt());
    }
}
