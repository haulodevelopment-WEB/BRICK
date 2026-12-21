package com.brick.profile.service;

import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.FieldValidationException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.profile.dto.MyProfileDto;
import com.brick.profile.dto.ProfessionalInfoDto.*;
import com.brick.profile.dto.UpdateMyProfileRequest;
import com.brick.profile.entity.*;
import com.brick.profile.repository.*;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.repository.UserProfileRepository;
import com.brick.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ProfileUpdateService {

    private static final Pattern PHONE_PATTERN = Pattern.compile("^[+0-9()\\s.-]{6,30}$");

    private final OrganizationAccessService accessService;
    private final UserRepository userRepository;
    private final UserProfileRepository userProfileRepository;
    private final EmployeeRepository employeeRepository;
    private final UserAddressRepository userAddressRepository;
    private final EmergencyContactRepository emergencyContactRepository;
    private final UserSkillRepository userSkillRepository;
    private final UserCertificationRepository userCertificationRepository;
    private final UserEducationRepository userEducationRepository;
    private final UserWorkExperienceRepository userWorkExperienceRepository;
    private final UserLanguageRepository userLanguageRepository;
    private final AuditLogService auditLogService;
    private final MyProfileService myProfileService;

    @Transactional
    public MyProfileDto updateMyProfile(UpdateMyProfileRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        assertActiveEmployee(ctx);

        User user = ctx.user();
        Employee employee = ctx.employee() != null
                ? ctx.employee()
                : accessService.ensureEmployeeForUser(ctx.organization(), user, ctx.role());

        UserProfile profile = userProfileRepository.findByUserId(user.getId())
                .orElseGet(() -> userProfileRepository.save(UserProfile.builder().user(user).build()));

        Map<String, Object> beforeState = captureProfileSnapshot(user, profile,
                userAddressRepository.findByUserId(user.getId()).orElse(null),
                emergencyContactRepository.findByUserId(user.getId()).orElse(null));

        boolean canEditName = accessService.canManageOrganizationAdmin(ctx);
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        applyNameChanges(req, user, profile, employee, canEditName, fieldErrors);
        applyPersonalFieldChanges(req, profile, employee, fieldErrors);
        applyAddressChanges(req.getAddress(), user);
        applyEmergencyContactChanges(req.getEmergencyContact(), user, fieldErrors);
        if (!fieldErrors.isEmpty()) {
            throw new FieldValidationException(fieldErrors.values().iterator().next(), fieldErrors);
        }

        userProfileRepository.save(profile);
        userRepository.save(user);
        if (employee != null) {
            employeeRepository.save(employee);
        }

        Map<String, Object> afterState = captureProfileSnapshot(user, profile,
                userAddressRepository.findByUserId(user.getId()).orElse(null),
                emergencyContactRepository.findByUserId(user.getId()).orElse(null));

        auditLogService.record(ctx.organization(), user, ctx.role(), "UPDATE_MY_PROFILE",
                "PROFILE", user.getId(), beforeState, afterState, "Updated personal details via My Profile");

        return myProfileService.getMyProfile();
    }

    @Transactional
    public SkillDto addSkill(SkillRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        assertActiveEmployee(ctx);

        String skillName = trimToNull(req.getSkillName());
        if (skillName == null) {
            throw new BadRequestException("Skill name is required");
        }
        String level = trimToNull(req.getProficiencyLevel());
        if (level == null) level = "INTERMEDIATE";

        UserSkill saved = userSkillRepository.save(UserSkill.builder()
                .user(ctx.user())
                .skillName(skillName)
                .proficiencyLevel(level.toUpperCase(Locale.ROOT))
                .yearsOfExperience(req.getYearsOfExperience())
                .build());

        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "ADD_PROFILE_SKILL",
                "USER_SKILL", saved.getId(), null, Map.of("skillName", saved.getSkillName(), "level", saved.getProficiencyLevel()),
                "Added skill to My Profile");

        return SkillDto.builder()
                .id(saved.getId())
                .skillName(saved.getSkillName())
                .proficiencyLevel(saved.getProficiencyLevel())
                .yearsOfExperience(saved.getYearsOfExperience())
                .build();
    }

    @Transactional
    public void deleteSkill(UUID skillId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        assertActiveEmployee(ctx);

        UserSkill skill = userSkillRepository.findByIdAndUserId(skillId, ctx.user().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Skill not found"));
        userSkillRepository.delete(skill);
        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "DELETE_PROFILE_SKILL",
                "USER_SKILL", skillId, Map.of("skillName", skill.getSkillName()), null, "Removed skill from My Profile");
    }

    @Transactional
    public CertificationDto addCertification(CertificationRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        assertActiveEmployee(ctx);

        String name = trimToNull(req.getName());
        if (name == null) {
            throw new BadRequestException("Certification name is required");
        }
        if (req.getIssuedDate() != null && req.getExpiryDate() != null && req.getExpiryDate().isBefore(req.getIssuedDate())) {
            throw new BadRequestException("Certification expiry date cannot be before issued date");
        }

        UserCertification saved = userCertificationRepository.save(UserCertification.builder()
                .user(ctx.user())
                .name(name)
                .issuingOrganization(trimToNull(req.getIssuingOrganization()))
                .credentialId(trimToNull(req.getCredentialId()))
                .credentialUrl(trimToNull(req.getCredentialUrl()))
                .issuedDate(req.getIssuedDate())
                .expiryDate(req.getExpiryDate())
                .verificationStatus("SELF_REPORTED")
                .build());

        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "ADD_PROFILE_CERTIFICATION",
                "USER_CERTIFICATION", saved.getId(), null, Map.of("name", saved.getName()), "Added certification to My Profile");

        return CertificationDto.builder()
                .id(saved.getId())
                .name(saved.getName())
                .issuingOrganization(saved.getIssuingOrganization())
                .credentialId(saved.getCredentialId())
                .credentialUrl(saved.getCredentialUrl())
                .issuedDate(saved.getIssuedDate())
                .expiryDate(saved.getExpiryDate())
                .verificationStatus(saved.getVerificationStatus())
                .build();
    }

    @Transactional
    public void deleteCertification(UUID certId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        assertActiveEmployee(ctx);

        UserCertification cert = userCertificationRepository.findByIdAndUserId(certId, ctx.user().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Certification not found"));
        userCertificationRepository.delete(cert);
        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "DELETE_PROFILE_CERTIFICATION",
                "USER_CERTIFICATION", certId, Map.of("name", cert.getName()), null, "Removed certification from My Profile");
    }

    @Transactional
    public EducationDto addEducation(EducationRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        assertActiveEmployee(ctx);

        String institution = trimToNull(req.getInstitution());
        if (institution == null) {
            throw new BadRequestException("Institution is required");
        }
        if (req.getStartYear() != null && req.getEndYear() != null && req.getEndYear() < req.getStartYear()) {
            throw new BadRequestException("End year cannot be earlier than start year");
        }

        UserEducation saved = userEducationRepository.save(UserEducation.builder()
                .user(ctx.user())
                .institution(institution)
                .degree(trimToNull(req.getDegree()))
                .fieldOfStudy(trimToNull(req.getFieldOfStudy()))
                .startYear(req.getStartYear())
                .endYear(req.getEndYear())
                .description(trimToNull(req.getDescription()))
                .build());

        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "ADD_PROFILE_EDUCATION",
                "USER_EDUCATION", saved.getId(), null, Map.of("institution", saved.getInstitution()), "Added education entry to My Profile");

        return EducationDto.builder()
                .id(saved.getId())
                .institution(saved.getInstitution())
                .degree(saved.getDegree())
                .fieldOfStudy(saved.getFieldOfStudy())
                .startYear(saved.getStartYear())
                .endYear(saved.getEndYear())
                .description(saved.getDescription())
                .build();
    }

    @Transactional
    public void deleteEducation(UUID educationId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        assertActiveEmployee(ctx);

        UserEducation edu = userEducationRepository.findByIdAndUserId(educationId, ctx.user().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Education entry not found"));
        userEducationRepository.delete(edu);
        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "DELETE_PROFILE_EDUCATION",
                "USER_EDUCATION", educationId, Map.of("institution", edu.getInstitution()), null, "Removed education entry from My Profile");
    }

    @Transactional
    public WorkExperienceDto addWorkExperience(WorkExperienceRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        assertActiveEmployee(ctx);

        String company = trimToNull(req.getCompanyName());
        String jobTitle = trimToNull(req.getJobTitle());
        if (company == null || jobTitle == null) {
            throw new BadRequestException("Company name and job title are required");
        }
        boolean isCurrent = Boolean.TRUE.equals(req.getCurrent());
        if (!isCurrent && req.getStartDate() != null && req.getEndDate() != null && req.getEndDate().isBefore(req.getStartDate())) {
            throw new BadRequestException("End date cannot be before start date");
        }

        UserWorkExperience saved = userWorkExperienceRepository.save(UserWorkExperience.builder()
                .user(ctx.user())
                .companyName(company)
                .jobTitle(jobTitle)
                .location(trimToNull(req.getLocation()))
                .startDate(req.getStartDate())
                .endDate(isCurrent ? null : req.getEndDate())
                .isCurrent(isCurrent)
                .summary(trimToNull(req.getSummary()))
                .build());

        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "ADD_PROFILE_EXPERIENCE",
                "USER_WORK_EXPERIENCE", saved.getId(), null, Map.of("companyName", saved.getCompanyName(), "jobTitle", saved.getJobTitle()),
                "Added work experience to My Profile");

        return WorkExperienceDto.builder()
                .id(saved.getId())
                .companyName(saved.getCompanyName())
                .jobTitle(saved.getJobTitle())
                .location(saved.getLocation())
                .startDate(saved.getStartDate())
                .endDate(saved.getEndDate())
                .current(Boolean.TRUE.equals(saved.getIsCurrent()))
                .summary(saved.getSummary())
                .build();
    }

    @Transactional
    public void deleteWorkExperience(UUID expId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        assertActiveEmployee(ctx);

        UserWorkExperience exp = userWorkExperienceRepository.findByIdAndUserId(expId, ctx.user().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Work experience entry not found"));
        userWorkExperienceRepository.delete(exp);
        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "DELETE_PROFILE_EXPERIENCE",
                "USER_WORK_EXPERIENCE", expId, Map.of("companyName", exp.getCompanyName()), null, "Removed work experience from My Profile");
    }

    @Transactional
    public LanguageDto addLanguage(LanguageRequest req) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        assertActiveEmployee(ctx);

        String langName = trimToNull(req.getLanguageName());
        if (langName == null) {
            throw new BadRequestException("Language name is required");
        }
        String prof = trimToNull(req.getProficiency());
        if (prof == null) prof = "Conversational";

        UserLanguage saved = userLanguageRepository.save(UserLanguage.builder()
                .user(ctx.user())
                .languageName(langName)
                .proficiency(prof)
                .build());

        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "ADD_PROFILE_LANGUAGE",
                "USER_LANGUAGE", saved.getId(), null, Map.of("languageName", saved.getLanguageName()), "Added language to My Profile");

        return LanguageDto.builder()
                .id(saved.getId())
                .languageName(saved.getLanguageName())
                .proficiency(saved.getProficiency())
                .build();
    }

    @Transactional
    public void deleteLanguage(UUID langId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        assertActiveEmployee(ctx);

        UserLanguage lang = userLanguageRepository.findByIdAndUserId(langId, ctx.user().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Language entry not found"));
        userLanguageRepository.delete(lang);
        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(), "DELETE_PROFILE_LANGUAGE",
                "USER_LANGUAGE", langId, Map.of("languageName", lang.getLanguageName()), null, "Removed language from My Profile");
    }

    private void applyNameChanges(UpdateMyProfileRequest req, User user, UserProfile profile, Employee employee, boolean canEditName, Map<String, String> fieldErrors) {
        String existingFirst = deriveFirstName(profile, employee, user);
        String existingLast = deriveLastName(profile, employee, user);
        String reqFirst = trimToNull(req.getFirstName());
        String reqMiddle = trimToNull(req.getMiddleName());
        String reqLast = trimToNull(req.getLastName());

        if (!canEditName) {
            boolean tryingFirstChange = reqFirst != null && !Objects.equals(reqFirst, existingFirst);
            boolean tryingLastChange = reqLast != null && !Objects.equals(reqLast, existingLast);
            if (tryingFirstChange || tryingLastChange) {
                throw new ForbiddenException("Organization policy restricts editing your legal first or last name. Contact an Owner or Admin.");
            }
        } else {
            if (req.getFirstName() != null) {
                if (reqFirst == null) {
                    fieldErrors.put("firstName", "First name is required");
                } else {
                    profile.setFirstName(reqFirst);
                    if (employee != null) employee.setFirstName(reqFirst);
                }
            }
            if (req.getMiddleName() != null) {
                profile.setMiddleName(reqMiddle);
            }
            if (req.getLastName() != null) {
                if (reqLast == null) {
                    fieldErrors.put("lastName", "Last name is required");
                } else {
                    profile.setLastName(reqLast);
                    if (employee != null) employee.setLastName(reqLast);
                }
            }

            String effectiveFirst = profile.getFirstName() != null ? profile.getFirstName() : existingFirst;
            String effectiveLast = profile.getLastName() != null ? profile.getLastName() : existingLast;
            String composed = String.join(" ",
                    Arrays.stream(new String[]{effectiveFirst, profile.getMiddleName(), effectiveLast})
                            .filter(s -> s != null && !s.isBlank())
                            .toList());
            if (!composed.isBlank()) {
                user.setFullName(composed);
                if (employee != null) {
                    employee.setFullName(composed);
                    employee.setInitials(OrganizationAccessService.computeInitials(composed));
                }
            }
        }

        if (req.getDisplayName() != null) {
            profile.setDisplayName(trimToNull(req.getDisplayName()));
        }
    }

    private void applyPersonalFieldChanges(UpdateMyProfileRequest req, UserProfile profile, Employee employee, Map<String, String> fieldErrors) {
        if (req.getDateOfBirth() != null) {
            if (req.getDateOfBirth().isAfter(LocalDate.now())) {
                fieldErrors.put("dateOfBirth", "Date of birth cannot be in the future");
            } else {
                profile.setDateOfBirth(req.getDateOfBirth());
            }
        }
        if (req.getGender() != null) {
            String g = trimToNull(req.getGender());
            if (g != null) {
                switch (g.toLowerCase(Locale.ROOT)) {
                    case "male" -> g = "Male";
                    case "female" -> g = "Female";
                    case "trans" -> g = "Trans";
                    default -> {
                        fieldErrors.put("gender", "Gender must be Male, Female, or Trans");
                        g = null;
                    }
                }
            }
            if (!fieldErrors.containsKey("gender")) {
                profile.setGender(g);
            }
        }
        if (req.getPersonalEmail() != null) {
            String personalEmail = trimToNull(req.getPersonalEmail());
            profile.setPersonalEmail(personalEmail != null ? personalEmail.toLowerCase(Locale.ROOT) : null);
        }
        if (req.getPhoneNumber() != null) {
            String phone = validatePhoneOrNull(req.getPhoneNumber(), "Phone number", "phoneNumber", fieldErrors);
            if (!fieldErrors.containsKey("phoneNumber")) {
                profile.setPhoneNumber(phone);
                if (employee != null) employee.setPhone(phone);
            }
        }
        if (req.getAlternatePhone() != null) {
            String alt = validatePhoneOrNull(req.getAlternatePhone(), "Alternate phone", "alternatePhone", fieldErrors);
            if (!fieldErrors.containsKey("alternatePhone")) {
                profile.setAlternatePhone(alt);
            }
        }
        if (req.getBio() != null) {
            String bio = trimToNull(req.getBio());
            profile.setBio(bio);
            if (employee != null) {
                employee.setDetailedBio(bio);
                employee.setShortBio(bio != null && bio.length() > 240 ? bio.substring(0, 237) + "..." : bio);
            }
        }
    }

    private void applyAddressChanges(UpdateMyProfileRequest.AddressInput input, User user) {
        if (input == null) return;
        UserAddress address = userAddressRepository.findByUserId(user.getId())
                .orElseGet(() -> UserAddress.builder().user(user).build());
        address.setStreetAddress(trimToNull(input.getStreetAddress()));
        address.setCity(trimToNull(input.getCity()));
        address.setState(trimToNull(input.getState()));
        address.setCountry(trimToNull(input.getCountry()));
        address.setPostalCode(trimToNull(input.getPostalCode()));
        userAddressRepository.save(address);
    }

    private void applyEmergencyContactChanges(UpdateMyProfileRequest.EmergencyContactInput input, User user, Map<String, String> fieldErrors) {
        if (input == null) return;
        if (Boolean.TRUE.equals(input.getClear())) {
            emergencyContactRepository.deleteByUserId(user.getId());
            return;
        }
        String name = trimToNull(input.getContactName());
        String phone = validatePhoneOrNull(input.getPhoneNumber(), "Emergency phone number", "emergencyContact.phoneNumber", fieldErrors);
        if (name == null && phone == null && trimToNull(input.getRelationship()) == null && !fieldErrors.containsKey("emergencyContact.phoneNumber")) {
            emergencyContactRepository.deleteByUserId(user.getId());
            return;
        }
        if (name == null) {
            fieldErrors.put("emergencyContact.contactName", "Emergency contact name is required when setting an emergency contact");
        }
        if (phone == null && !fieldErrors.containsKey("emergencyContact.phoneNumber")) {
            fieldErrors.put("emergencyContact.phoneNumber", "Emergency contact phone number is required when setting an emergency contact");
        }
        String alt = validatePhoneOrNull(input.getAlternatePhone(), "Emergency alternate phone", "emergencyContact.alternatePhone", fieldErrors);
        if (fieldErrors.containsKey("emergencyContact.contactName")
                || fieldErrors.containsKey("emergencyContact.phoneNumber")
                || fieldErrors.containsKey("emergencyContact.alternatePhone")) {
            return;
        }
        EmergencyContact ec = emergencyContactRepository.findByUserId(user.getId())
                .orElseGet(() -> EmergencyContact.builder().user(user).build());
        ec.setContactName(name);
        ec.setRelationship(trimToNull(input.getRelationship()));
        ec.setPhoneNumber(phone);
        ec.setAlternatePhone(alt);
        emergencyContactRepository.save(ec);
    }

    private String validatePhoneOrNull(String raw, String fieldLabel, String fieldKey, Map<String, String> fieldErrors) {
        String trimmed = trimToNull(raw);
        if (trimmed == null) return null;
        if (!PHONE_PATTERN.matcher(trimmed).matches()) {
            fieldErrors.put(fieldKey, fieldLabel + " format is invalid");
            return null;
        }
        return trimmed;
    }

    private Map<String, Object> captureProfileSnapshot(User user, UserProfile profile, UserAddress addr, EmergencyContact ec) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("fullName", user.getFullName());
        map.put("displayName", profile.getDisplayName());
        map.put("personalEmail", profile.getPersonalEmail());
        map.put("phoneNumber", profile.getPhoneNumber());
        map.put("alternatePhone", profile.getAlternatePhone());
        map.put("bio", profile.getBio());
        map.put("country", addr != null ? addr.getCountry() : null);
        map.put("city", addr != null ? addr.getCity() : null);
        map.put("hasEmergencyContact", ec != null);
        return map;
    }

    private String deriveFirstName(UserProfile p, Employee e, User u) {
        if (p.getFirstName() != null && !p.getFirstName().isBlank()) return p.getFirstName();
        if (e != null && e.getFirstName() != null && !e.getFirstName().isBlank()) return e.getFirstName();
        if (u.getFullName() == null || u.getFullName().isBlank()) return null;
        return u.getFullName().trim().split("\\s+")[0];
    }

    private String deriveLastName(UserProfile p, Employee e, User u) {
        if (p.getLastName() != null && !p.getLastName().isBlank()) return p.getLastName();
        if (e != null && e.getLastName() != null && !e.getLastName().isBlank()) return e.getLastName();
        if (u.getFullName() == null || u.getFullName().isBlank()) return null;
        String[] parts = u.getFullName().trim().split("\\s+");
        return parts.length > 1 ? parts[parts.length - 1] : null;
    }

    private void assertActiveEmployee(AccessContext ctx) {
        if (ctx.employee() != null && "DEACTIVATED".equalsIgnoreCase(ctx.employee().getStatus())) {
            throw new ForbiddenException("Deactivated employees cannot modify profile information");
        }
    }

    private static String trimToNull(String val) {
        if (val == null) return null;
        String trimmed = val.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
