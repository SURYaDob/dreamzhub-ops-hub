package com.dreamzhub.ops.dto;

import com.dreamzhub.ops.model.AuditLog;

import java.time.LocalDateTime;

public record AuditLogResponse(
        Long id,
        String actorName,
        String actorEmail,
        String action,
        String entityType,
        String entityId,
        String details,
        LocalDateTime createdAt) {

    public static AuditLogResponse from(AuditLog log) {
        return new AuditLogResponse(
                log.getId(),
                log.getActorName(),
                log.getActorEmail(),
                log.getAction(),
                log.getEntityType(),
                log.getEntityId(),
                log.getDetails(),
                log.getCreatedAt());
    }
}
