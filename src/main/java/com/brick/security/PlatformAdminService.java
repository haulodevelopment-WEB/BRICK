package com.brick.security;

import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.organization.entity.MembershipRole;
import com.brick.organization.entity.Organization;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.organization.repository.OrganizationRepository;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.security.dto.CreatePlatformSupportGrantRequestDto;
import com.brick.security.dto.PlatformSupportGrantDto;
import com.brick.security.entity.PlatformSupportGrant;
import com.brick.security.repository.PlatformSupportGrantRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Service for BRICK Platform Administrators (strictly isolated from customer business-unit L1-L5 roles).
 */
@Service
@RequiredArgsConstructor
public class PlatformAdminService {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final PlatformSupportGrantRepository supportGrantRepository;
    private final OrganizationAccessService accessService;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public Map<String, Object> getPlatformHealth() {
        User platformUser = requirePlatformAdmin();
        long orgCount = organizationRepository.count();
        long userCount = userRepository.count();
        Instant now = Instant.now();
        long activeGrants = supportGrantRepository.findActiveByPlatformUserIdWithDetails(platformUser.getId())
                .stream().filter(g -> g.getExpiresAt().isAfter(now)).count();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "UP");
        result.put("platformAdminEmail", platformUser.getEmail());
        result.put("tenantCount", orgCount);
        result.put("totalUserAccounts", userCount);
        result.put("activeSupportGrants", activeGrants);
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTenants() {
        requirePlatformAdmin();
        return organizationRepository.findAll().stream()
                .map(org -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", org.getId());
                    m.put("name", org.getName());
                    m.put("status", org.getStatus() != null ? org.getStatus().name() : "ACTIVE");
                    m.put("createdAt", org.getCreatedAt());
                    return m;
                })
                .toList();
    }

    /**
     * Only the customer Business Unit Owner (L5) may grant a bounded, audited support session
     * to a verified Platform Administrator.
     */
    @Transactional
    public PlatformSupportGrantDto grantSupportAccess(CreatePlatformSupportGrantRequestDto req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (ctx.role() != MembershipRole.OWNER) {
            throw new ForbiddenException("Only a Business Unit Owner can authorize Platform support access");
        }
        if (req == null || (req.getPlatformUserId() == null && (req.getPlatformUserEmail() == null || req.getPlatformUserEmail().isBlank()))) {
            throw new BadRequestException("Target platformUserId or platformUserEmail is required");
        }
        if (req.getReason() == null || req.getReason().isBlank()) {
            throw new BadRequestException("Support ticket or reason is required for audited platform access");
        }
        int minutes = req.getDurationMinutes() != null ? req.getDurationMinutes() : 60;
        if (minutes < 5 || minutes > 480) {
            throw new BadRequestException("Support grant duration must be between 5 and 480 minutes");
        }

        User platformUser = req.getPlatformUserId() != null
                ? userRepository.findById(req.getPlatformUserId()).orElseThrow(() -> new ResourceNotFoundException("Platform user not found"))
                : userRepository.findByEmailIgnoreCase(req.getPlatformUserEmail().trim()).orElseThrow(() -> new ResourceNotFoundException("Platform user not found"));
        if (!platformUser.isPlatformAdmin() || platformUser.getStatus() != UserStatus.ACTIVE) {
            throw new BadRequestException("Target user is not an active Platform Administrator");
        }

        Organization org = ctx.organization();
        PlatformSupportGrant grant = supportGrantRepository.save(PlatformSupportGrant.builder()
                .id(UUID.randomUUID())
                .platformUser(platformUser)
                .organization(org)
                .grantedByUser(ctx.user())
                .reason(req.getReason().trim())
                .active(true)
                .expiresAt(Instant.now().plus(minutes, ChronoUnit.MINUTES))
                .build());

        auditLogService.record(org, ctx.user(), ctx.role(), "PLATFORM_SUPPORT_GRANTED", "PLATFORM_SUPPORT_GRANT", grant.getId(),
                null, Map.of("platformUserEmail", platformUser.getEmail(), "expiresAt", grant.getExpiresAt().toString()),
                grant.getReason());
        return toGrantDto(grant);
    }

    @Transactional(readOnly = true)
    public List<PlatformSupportGrantDto> listOrgSupportGrants() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (ctx.role() != MembershipRole.OWNER && !accessService.canManagePermissions(ctx)) {
            throw new ForbiddenException("Insufficient permissions to view platform support grants");
        }
        return supportGrantRepository.findByOrganizationIdWithDetails(ctx.organization().getId())
                .stream()
                .map(this::toGrantDto)
                .toList();
    }

    @Transactional
    public Map<String, Object> getAuditedTenantSupportOverview(UUID orgId) {
        User platformUser = requirePlatformAdmin();
        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Business unit not found: " + orgId));
        Instant now = Instant.now();
        PlatformSupportGrant grant = supportGrantRepository.findActiveByPlatformUserIdWithDetails(platformUser.getId())
                .stream()
                .filter(g -> Objects.equals(g.getOrganization().getId(), orgId) && g.getExpiresAt().isAfter(now))
                .findFirst()
                .orElseThrow(() -> {
                    auditLogService.recordSecurityDenial(org, platformUser, null,
                            "PLATFORM_SUPPORT_ACCESS_DENIED", "ORGANIZATION", orgId,
                            "No active owner-approved platform support grant");
                    return new ForbiddenException("Platform Administrator has no active authorized support grant for this business unit");
                });

        auditLogService.record(org, platformUser, null, "PLATFORM_SUPPORT_ACCESS", "ORGANIZATION", orgId,
                null, Map.of("grantId", grant.getId().toString(), "platformUserEmail", platformUser.getEmail()),
                "Support inspection under grant: " + grant.getReason());

        long activeMembers = membershipRepository.findByOrganizationIdAndStatusWithUser(
                orgId, com.brick.organization.entity.MembershipStatus.ACTIVE).size();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("organizationId", org.getId());
        result.put("organizationName", org.getName());
        result.put("status", org.getStatus().name());
        result.put("activeMemberCount", activeMembers);
        result.put("grantId", grant.getId());
        result.put("grantExpiresAt", grant.getExpiresAt());
        return result;
    }

    @Transactional
    public void revokeSupportGrant(UUID grantId) {
        CustomUserDetails cud = SecurityUtils.getRequiredAuthenticatedUser();
        User actor = userRepository.findById(cud.getId())
                .orElseThrow(() -> new ForbiddenException("Authenticated user not found"));
        PlatformSupportGrant grant = supportGrantRepository.findById(grantId)
                .orElseThrow(() -> new ResourceNotFoundException("Support grant not found: " + grantId));

        boolean isGrantRecipient = Objects.equals(grant.getPlatformUser().getId(), actor.getId()) && actor.isPlatformAdmin();
        boolean isOrgOwner = false;
        if (cud.getActiveOrganizationId() != null && Objects.equals(grant.getOrganization().getId(), cud.getActiveOrganizationId())) {
            AccessContext ctx = accessService.requireAuthenticatedContext();
            isOrgOwner = ctx.role() == MembershipRole.OWNER;
        }
        if (!isGrantRecipient && !isOrgOwner) {
            throw new ForbiddenException("You do not have permission to revoke this platform support grant");
        }
        grant.setActive(false);
        grant.setRevokedAt(Instant.now());
        grant.setRevokedByUser(actor);
        supportGrantRepository.save(grant);
        auditLogService.record(grant.getOrganization(), actor, isOrgOwner ? MembershipRole.OWNER : null,
                "PLATFORM_SUPPORT_REVOKED", "PLATFORM_SUPPORT_GRANT", grant.getId(),
                Map.of("active", true), Map.of("active", false), "Support grant revoked");
    }

    private User requirePlatformAdmin() {
        CustomUserDetails cud = SecurityUtils.getRequiredAuthenticatedUser();
        User user = userRepository.findById(cud.getId())
                .orElseThrow(() -> new ForbiddenException("Authenticated user not found"));
        if (!user.isPlatformAdmin() || user.getStatus() != UserStatus.ACTIVE) {
            throw new ForbiddenException("Platform Administrator privileges are required");
        }
        return user;
    }

    private PlatformSupportGrantDto toGrantDto(PlatformSupportGrant g) {
        return PlatformSupportGrantDto.builder()
                .id(g.getId())
                .platformUserId(g.getPlatformUser().getId())
                .platformUserName(g.getPlatformUser().getFullName())
                .platformUserEmail(g.getPlatformUser().getEmail())
                .organizationId(g.getOrganization().getId())
                .organizationName(g.getOrganization().getName())
                .grantedByUserId(g.getGrantedByUser().getId())
                .grantedByName(g.getGrantedByUser().getFullName())
                .reason(g.getReason())
                .active(g.isActive())
                .expiresAt(g.getExpiresAt())
                .createdAt(g.getCreatedAt())
                .build();
    }
}
