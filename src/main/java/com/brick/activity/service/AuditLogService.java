package com.brick.activity.service;

import com.brick.activity.entity.AuditLog;
import com.brick.activity.repository.AuditLogRepository;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.Organization;
import com.brick.user.entity.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Records immutable administrative and organizational changes for security auditing.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class AuditLogService {

    private static final ObjectMapper AUDIT_MAPPER = new ObjectMapper()
            .findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final AuditLogRepository auditLogRepository;

    @Transactional
    public AuditLog record(
            Organization organization,
            User actorUser,
            MembershipRole actorRole,
            String action,
            String entityType,
            UUID entityId,
            Object beforeState,
            Object afterState,
            String reason) {
        return saveAuditEntry(organization, actorUser, actorRole, action, entityType, entityId, beforeState, afterState, reason);
    }

    /**
     * Persists a security denial audit entry in an independent transaction so the audit record
     * survives even when the caller transaction rolls back upon throwing ForbiddenException.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog recordSecurityDenial(
            Organization organization,
            User actorUser,
            MembershipRole actorRole,
            String action,
            String entityType,
            UUID entityId,
            String reason) {
        return saveAuditEntry(organization, actorUser, actorRole, action, entityType, entityId, null, null, reason);
    }

    private AuditLog saveAuditEntry(
            Organization organization,
            User actorUser,
            MembershipRole actorRole,
            String action,
            String entityType,
            UUID entityId,
            Object beforeState,
            Object afterState,
            String reason) {
        AuditLog entry = AuditLog.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .actorUser(actorUser)
                .actorEmail(actorUser != null ? actorUser.getEmail() : null)
                .actorRole(actorRole != null ? actorRole.name() : null)
                .action(action)
                .entityType(entityType)
                .entityId(entityId)
                .beforeJson(serializeSafely(beforeState))
                .afterJson(serializeSafely(afterState))
                .reason(reason)
                .build();
        return auditLogRepository.save(entry);
    }

    private String serializeSafely(Object obj) {
        if (obj == null) {
            return null;
        }
        if (obj instanceof String str) {
            return str;
        }
        try {
            return AUDIT_MAPPER.writeValueAsString(obj);
        } catch (Exception ex) {
            log.warn("Failed to serialize audit payload cleanly", ex);
            return String.valueOf(obj);
        }
    }
}
