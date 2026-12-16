package com.dreamzhub.ops.service;

import com.dreamzhub.ops.dto.AuditLogResponse;
import com.dreamzhub.ops.dto.PageResponse;
import com.dreamzhub.ops.model.AuditLog;
import com.dreamzhub.ops.model.User;
import com.dreamzhub.ops.repository.AuditLogRepository;
import com.dreamzhub.ops.security.CurrentUserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final CurrentUserService currentUserService;

    public AuditService(AuditLogRepository auditLogRepository, CurrentUserService currentUserService) {
        this.auditLogRepository = auditLogRepository;
        this.currentUserService = currentUserService;
    }

    public void record(String action, String entityType, Object entityId, String details) {
        String actorEmail = "system";
        String actorName = "System";
        try {
            User actor = currentUserService.requireCurrentUser();
            actorEmail = actor.getEmail();
            actorName = actor.getName();
        } catch (Exception ignored) {
            // Webhooks and background tasks have no logged-in user.
        }
        String detailText = details != null && details.length() > 1000 ? details.substring(0, 1000) : details;
        auditLogRepository.save(new AuditLog(
                actorEmail,
                actorName,
                action,
                entityType,
                entityId == null ? null : String.valueOf(entityId),
                detailText));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> list(String entityType, int page, int size) {
        List<AuditLogResponse> all = auditLogRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(log -> entityType == null || entityType.isBlank()
                        || log.getEntityType().equalsIgnoreCase(entityType.trim()))
                .map(AuditLogResponse::from)
                .toList();
        return PageResponse.of(all, page, size);
    }
}
