package com.brick.profile.service;

import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.employee.entity.Employee;
import com.brick.organization.entity.MembershipRole;
import com.brick.profile.dto.EmployeePrivacyDto;
import com.brick.profile.entity.EmployeePrivacySetting;
import com.brick.profile.repository.EmployeePrivacySettingRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Manages user-configurable profile privacy settings while enforcing mandatory
 * field-level security constraints when another user views an employee profile.
 */
@Service
@RequiredArgsConstructor
public class ProfilePrivacyService {

    private static final Set<String> GENERAL_LEVELS = Set.of("ORGANIZATION", "TEAM", "MANAGEMENT", "HR_ONLY", "PRIVATE");
    private static final Set<String> RESTRICTED_PII_LEVELS = Set.of("PRIVATE", "HR_ONLY");
    private static final Set<String> DOC_LEVELS = Set.of("EXPLICIT", "HR_ONLY", "PRIVATE");

    private final EmployeePrivacySettingRepository privacyRepository;
    private final OrganizationAccessService accessService;
    private final AuditLogService auditLogService;

    public record ResolvedFieldVisibility(
            boolean self,
            boolean canViewEmail,
            boolean canViewPhone,
            boolean canViewBio,
            boolean canViewDateOfBirth,
            boolean canViewAddress,
            boolean canViewEmergencyContact,
            boolean canViewPerformance,
            boolean canViewDocuments,
            boolean canViewWorkDetails,
            boolean canViewHrConfidential,
            String viewerRelationship
    ) {}

    @Transactional(readOnly = true)
    public EmployeePrivacyDto getPrivacySettings(AccessContext ctx) {
        EmployeePrivacySetting setting = findOrDefault(ctx.organization().getId(), ctx.user().getId());
        return toDto(setting);
    }

    @Transactional(readOnly = true)
    public EmployeePrivacySetting findOrDefault(UUID orgId, UUID userId) {
        if (orgId == null || userId == null) {
            return EmployeePrivacySetting.builder().build();
        }
        return privacyRepository.findByOrganizationIdAndUserId(orgId, userId)
                .orElseGet(() -> EmployeePrivacySetting.builder().build());
    }

    @Transactional
    public EmployeePrivacyDto updatePrivacySettings(AccessContext ctx, EmployeePrivacyDto req) {
        if (req == null) {
            throw new BadRequestException("Privacy settings payload is required");
        }
        EmployeePrivacySetting entity = privacyRepository
                .findByOrganizationIdAndUserId(ctx.organization().getId(), ctx.user().getId())
                .orElseGet(() -> EmployeePrivacySetting.builder()
                        .id(UUID.randomUUID())
                        .organization(ctx.organization())
                        .user(ctx.user())
                        .build());

        Map<String, Object> before = snapshot(entity);

        if (req.getPhoneVisibility() != null) {
            entity.setPhoneVisibility(validateLevel(req.getPhoneVisibility(), GENERAL_LEVELS, "phoneVisibility"));
        }
        if (req.getBioVisibility() != null) {
            entity.setBioVisibility(validateLevel(req.getBioVisibility(), GENERAL_LEVELS, "bioVisibility"));
        }
        if (req.getEmailVisibility() != null) {
            entity.setEmailVisibility(validateLevel(req.getEmailVisibility(), GENERAL_LEVELS, "emailVisibility"));
        }
        if (req.getDateOfBirthVisibility() != null) {
            entity.setDateOfBirthVisibility(validateLevel(req.getDateOfBirthVisibility(), RESTRICTED_PII_LEVELS, "dateOfBirthVisibility"));
        }
        if (req.getAddressVisibility() != null) {
            entity.setAddressVisibility(validateLevel(req.getAddressVisibility(), RESTRICTED_PII_LEVELS, "addressVisibility"));
        }
        if (req.getEmergencyContactVisibility() != null) {
            entity.setEmergencyContactVisibility(validateLevel(req.getEmergencyContactVisibility(), RESTRICTED_PII_LEVELS, "emergencyContactVisibility"));
        }
        if (req.getPerformanceVisibility() != null) {
            entity.setPerformanceVisibility(validateLevel(req.getPerformanceVisibility(), GENERAL_LEVELS, "performanceVisibility"));
        }
        if (req.getDocumentsVisibility() != null) {
            entity.setDocumentsVisibility(validateLevel(req.getDocumentsVisibility(), DOC_LEVELS, "documentsVisibility"));
        }

        EmployeePrivacySetting saved = privacyRepository.save(entity);
        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "UPDATE_PRIVACY_SETTINGS",
                "PROFILE_PRIVACY", ctx.user().getId(), before, snapshot(saved),
                "Updated profile visibility & privacy preferences");
        return toDto(saved);
    }

    /**
     * Evaluates effective visibility by intersecting mandatory security scope rules with the
     * target employee's privacy preferences. Privacy choices can tighten access, never bypass policy.
     */
    @Transactional(readOnly = true)
    public ResolvedFieldVisibility resolveFieldVisibility(AccessContext viewerCtx, Employee targetEmp) {
        if (viewerCtx == null || targetEmp == null) {
            return new ResolvedFieldVisibility(false, false, false, false, false, false, false, false, false, false, false, "Unauthorized");
        }
        boolean isSelf = viewerCtx.employee() != null && Objects.equals(viewerCtx.employee().getId(), targetEmp.getId());
        if (isSelf) {
            return new ResolvedFieldVisibility(true, true, true, true, true, true, true, true, true, true, true, "Own Profile");
        }

        boolean isOwner = viewerCtx.role() == MembershipRole.OWNER;
        boolean isAdmin = viewerCtx.role() == MembershipRole.ADMIN;
        boolean isHr = accessService.isHrOrOperations(viewerCtx);
        boolean isManagerInScope = viewerCtx.role() == MembershipRole.MANAGER && accessService.isEmployeeInManagerScope(viewerCtx, targetEmp);
        boolean isDeptHead = targetEmp.getDepartment() != null && accessService.isEmployeeInLedDepartment(viewerCtx, targetEmp);
        boolean isTeamLeadOfTarget = accessService.leadsEmployeeTeam(viewerCtx, targetEmp);
        boolean isTeammate = accessService.sharesActiveTeam(viewerCtx, targetEmp);
        boolean canViewEmployee = accessService.canViewEmployee(viewerCtx, targetEmp);

        String relationship = isOwner ? "Business Unit Owner"
                : isHr ? "HR / Operations"
                : isAdmin ? "Organization Admin"
                : isDeptHead ? "Department Head"
                : isManagerInScope ? "Assigned Manager"
                : isTeamLeadOfTarget ? "Team Lead"
                : isTeammate ? "Teammate"
                : "Viewer";

        boolean isManagementAudience = isOwner || isAdmin || isHr || isDeptHead || isManagerInScope || isTeamLeadOfTarget;
        boolean canViewHrPii = accessService.canViewHrConfidentialDetails(viewerCtx, targetEmp);
        boolean canViewWork = accessService.canViewPrivateEmployeeDetails(viewerCtx, targetEmp)
                || isManagerInScope || isDeptHead || isTeamLeadOfTarget;

        EmployeePrivacySetting setting = targetEmp.getUser() != null
                ? findOrDefault(targetEmp.getOrganization().getId(), targetEmp.getUser().getId())
                : EmployeePrivacySetting.builder().build();

        boolean emailVisible = matchesAudience(setting.getEmailVisibility(), canViewEmployee, isTeammate, isManagementAudience, isHr) && canViewWork;
        boolean phoneVisible = matchesAudience(setting.getPhoneVisibility(), canViewEmployee, isTeammate, isManagementAudience, isHr);
        boolean bioVisible = matchesAudience(setting.getBioVisibility(), canViewEmployee, isTeammate, isManagementAudience, isHr);
        boolean dobVisible = canViewHrPii && "HR_ONLY".equalsIgnoreCase(setting.getDateOfBirthVisibility());
        boolean addressVisible = canViewHrPii && "HR_ONLY".equalsIgnoreCase(setting.getAddressVisibility());
        boolean emergencyVisible = canViewHrPii && "HR_ONLY".equalsIgnoreCase(setting.getEmergencyContactVisibility());
        boolean perfVisible = matchesAudience(setting.getPerformanceVisibility(), canViewEmployee, isTeammate, isManagementAudience, isHr) && canViewWork;
        boolean docsVisible = !"PRIVATE".equalsIgnoreCase(setting.getDocumentsVisibility())
                && (!"HR_ONLY".equalsIgnoreCase(setting.getDocumentsVisibility()) || isHr);

        return new ResolvedFieldVisibility(
                false,
                emailVisible,
                phoneVisible,
                bioVisible,
                dobVisible,
                addressVisible,
                emergencyVisible,
                perfVisible,
                docsVisible,
                canViewWork,
                canViewHrPii,
                relationship
        );
    }

    private boolean matchesAudience(
            String rule, boolean canViewEmp, boolean isTeammate, boolean isManagement, boolean isHr) {
        String norm = rule != null ? rule.trim().toUpperCase(Locale.ROOT) : "PRIVATE";
        return switch (norm) {
            case "ORGANIZATION" -> canViewEmp;
            case "TEAM" -> isTeammate || isManagement;
            case "MANAGEMENT" -> isManagement;
            case "HR_ONLY" -> isHr;
            case "PRIVATE" -> false;
            default -> false;
        };
    }

    private String validateLevel(String raw, Set<String> allowed, String fieldName) {
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw new BadRequestException("Invalid visibility level '" + raw + "' for " + fieldName);
        }
        return normalized;
    }

    public EmployeePrivacyDto toDto(EmployeePrivacySetting e) {
        return EmployeePrivacyDto.builder()
                .phoneVisibility(e.getPhoneVisibility())
                .bioVisibility(e.getBioVisibility())
                .emailVisibility(e.getEmailVisibility())
                .dateOfBirthVisibility(e.getDateOfBirthVisibility())
                .addressVisibility(e.getAddressVisibility())
                .emergencyContactVisibility(e.getEmergencyContactVisibility())
                .performanceVisibility(e.getPerformanceVisibility())
                .documentsVisibility(e.getDocumentsVisibility())
                .build();
    }

    private Map<String, Object> snapshot(EmployeePrivacySetting e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("phoneVisibility", e.getPhoneVisibility());
        m.put("bioVisibility", e.getBioVisibility());
        m.put("emailVisibility", e.getEmailVisibility());
        m.put("dateOfBirthVisibility", e.getDateOfBirthVisibility());
        m.put("addressVisibility", e.getAddressVisibility());
        m.put("emergencyContactVisibility", e.getEmergencyContactVisibility());
        m.put("performanceVisibility", e.getPerformanceVisibility());
        m.put("documentsVisibility", e.getDocumentsVisibility());
        return m;
    }
}
