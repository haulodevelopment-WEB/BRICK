package com.brick.profile.sharing.service;

import com.brick.activity.service.AuditLogService;
import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.employee.entity.Employee;
import com.brick.employee.repository.EmployeeRepository;
import com.brick.organization.entity.MembershipStatus;
import com.brick.organization.entity.Organization;
import com.brick.organization.entity.OrganizationMembership;
import com.brick.organization.repository.OrganizationMembershipRepository;
import com.brick.profile.dto.MyProfileDto;
import com.brick.profile.dto.MyProfileDto.TeamMembershipSummaryDto;
import com.brick.profile.dto.MyProfileDto.WorkSummaryDto;
import com.brick.profile.entity.UserSkill;
import com.brick.profile.repository.UserCertificationRepository;
import com.brick.profile.repository.UserPreferenceRepository;
import com.brick.profile.repository.UserSkillRepository;
import com.brick.profile.service.MyProfileService;
import com.brick.profile.sharing.dto.ProfileSharingDto.*;
import com.brick.profile.sharing.entity.*;
import com.brick.profile.sharing.generator.ProfileCardGenerator;
import com.brick.profile.sharing.generator.ProfilePdfGenerator;
import com.brick.profile.sharing.generator.QrCodeGenerator;
import com.brick.profile.sharing.repository.*;
import com.brick.project.entity.Project;
import com.brick.project.entity.ProjectStatus;
import com.brick.project.repository.ProjectMemberRepository;
import com.brick.project.repository.ProjectRepository;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import com.brick.security.repository.UserRoleAssignmentRepository;
import com.brick.task.entity.TaskStatus;
import com.brick.task.repository.TaskRepository;
import com.brick.team.entity.TeamMember;
import com.brick.team.repository.TeamMemberRepository;
import com.brick.user.entity.User;
import com.brick.user.entity.UserProfile;
import com.brick.user.entity.UserStatus;
import com.brick.user.repository.UserProfileRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class ProfileSharingService {

    public static final List<String> ALL_DOC_FIELD_KEYS = List.of(
            "IDENTITY", "JOB_TITLE", "SUMMARY", "ORGANIZATION", "DEPARTMENT",
            "EMAIL", "PHONE", "LOCATION", "WEBSITE", "EMPLOYMENT",
            "HIERARCHY", "SKILLS", "WORK_SUMMARY", "ACHIEVEMENTS"
    );

    public static final List<String> DEFAULT_DOC_FIELDS = List.of(
            "IDENTITY", "JOB_TITLE", "SUMMARY", "ORGANIZATION", "DEPARTMENT",
            "EMAIL", "EMPLOYMENT", "SKILLS", "WORK_SUMMARY", "ACHIEVEMENTS"
    );

    public static final List<String> ALL_CARD_FIELD_KEYS = List.of(
            "IDENTITY", "PROFILE_PHOTO", "JOB_TITLE", "ORGANIZATION",
            "DEPARTMENT", "EXPERIENCE", "EMAIL", "PHONE", "LOCATION",
            "SKILLS", "SUMMARY", "WEBSITE", "QR_CODE"
    );

    public static final List<String> DEFAULT_CARD_FIELDS = List.of(
            "IDENTITY", "PROFILE_PHOTO", "JOB_TITLE", "ORGANIZATION",
            "DEPARTMENT", "EXPERIENCE", "EMAIL", "QR_CODE"
    );

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final DateTimeFormatter JOIN_FMT = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH);
    private static final ObjectMapper JSON = new ObjectMapper()
            .findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final ProfileSharePreferenceRepository preferenceRepository;
    private final ProfileShareDocumentRepository documentRepository;
    private final ProfileShareCardRepository cardRepository;
    private final ProfileShareLinkRepository linkRepository;
    private final ProfileShareRecipientRepository recipientRepository;
    private final ProfileShareHistoryRepository historyRepository;

    private final OrganizationAccessService accessService;
    private final MyProfileService myProfileService;
    private final UserSkillRepository userSkillRepository;
    private final UserCertificationRepository userCertificationRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TaskRepository taskRepository;
    private final UserRoleAssignmentRepository userRoleAssignmentRepository;
    private final ApplicationContext applicationContext;

    @Value("${app.mail.from:no-reply@brick.local}")
    private String fromAddress;
    private final UserProfileRepository userProfileRepository;
    private final UserPreferenceRepository userPreferenceRepository;
    private final EmployeeRepository employeeRepository;
    private final OrganizationMembershipRepository membershipRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    @Value("${brick.sharing.storage-dir:data/private-share-assets}")
    private String storageBaseDir;

    public record BinaryAsset(byte[] bytes, String filename, String contentType) {}

    @Transactional
    public ProfileSharePreviewDTO getSharePreview(
            List<String> requestedDocFields,
            List<String> requestedCardFields,
            String baseUrl) {
        AccessContext ctx = requireShareAuthority();
        ProfileSnapshotData source = buildApprovedSnapshotForCurrentUser(ctx);
        ProfileSharePreferencesDTO prefs = getOrCreatePreferencesDto(ctx);

        List<String> docFields = normalizeDocFields(
                requestedDocFields != null && !requestedDocFields.isEmpty() ? requestedDocFields : prefs.getDefaultDocFields());
        List<String> cardFields = normalizeCardFields(
                requestedCardFields != null && !requestedCardFields.isEmpty() ? requestedCardFields : prefs.getDefaultCardFields());

        boolean personal = isPersonalOrg(ctx.organization());
        return ProfileSharePreviewDTO.builder()
                .canShareOwnProfile(true)
                .canShareExternal(canShareExternal(ctx))
                .sourceProfile(source)
                .documentPreview(filterForDocument(source, docFields))
                .cardPreview(filterForCard(source, cardFields))
                .selectedDocumentFields(docFields)
                .selectedCardFields(cardFields)
                .documentFieldOptions(buildDocFieldOptions(source, docFields, personal))
                .cardFieldOptions(buildCardFieldOptions(source, cardFields, personal))
                .preferences(prefs)
                .build();
    }

    @Transactional
    public ProfileSharePreferencesDTO getSharePreferences() {
        AccessContext ctx = requireShareAuthority();
        return getOrCreatePreferencesDto(ctx);
    }

    @Transactional
    public ProfileSharePreferencesDTO updateSharePreferences(ProfileSharePreferencesDTO req) {
        AccessContext ctx = requireShareAuthority();
        ProfileSharePreference entity = preferenceRepository
                .findByOrganizationIdAndUserId(ctx.organization().getId(), ctx.user().getId())
                .orElseGet(() -> ProfileSharePreference.builder()
                        .id(UUID.randomUUID())
                        .organization(ctx.organization())
                        .user(ctx.user())
                        .build());

        List<String> docFields = normalizeDocFields(req != null ? req.getDefaultDocFields() : null);
        List<String> cardFields = normalizeCardFields(req != null ? req.getDefaultCardFields() : null);
        entity.setDefaultDocFields(String.join(",", docFields));
        entity.setDefaultCardFields(String.join(",", cardFields));
        if (req != null && req.getDefaultDocTheme() != null && !req.getDefaultDocTheme().isBlank()) {
            entity.setDefaultDocTheme(req.getDefaultDocTheme().trim().toUpperCase(Locale.ROOT));
        }
        if (req != null && req.getDefaultCardTheme() != null && !req.getDefaultCardTheme().isBlank()) {
            entity.setDefaultCardTheme(req.getDefaultCardTheme().trim().toUpperCase(Locale.ROOT));
        }
        if (req != null && req.getDefaultPageFormat() != null && !req.getDefaultPageFormat().isBlank()) {
            entity.setDefaultPageFormat(req.getDefaultPageFormat().trim().toUpperCase(Locale.ROOT));
        }
        if (req != null) {
            entity.setDefaultAllowDownload(req.isDefaultAllowDownload());
            if (req.getDefaultProfileMode() != null && ("SNAPSHOT".equalsIgnoreCase(req.getDefaultProfileMode())
                    || "LIVE".equalsIgnoreCase(req.getDefaultProfileMode()))) {
                entity.setDefaultProfileMode(req.getDefaultProfileMode().trim().toUpperCase(Locale.ROOT));
            }
        }
        entity = preferenceRepository.save(entity);
        return toPreferencesDto(entity);
    }

    @Transactional
    public GeneratedDocumentResponseDTO generateDocument(ProfileDocumentRequestDTO req) {
        AccessContext ctx = requireShareAuthority();
        ProfileSnapshotData source = buildApprovedSnapshotForCurrentUser(ctx);
        List<String> selected = normalizeDocFields(req != null ? req.getSelectedFields() : null);
        ProfileSnapshotData docData = filterForDocument(source, selected);

        String title = req != null && req.getDocumentTitle() != null && !req.getDocumentTitle().isBlank()
                ? req.getDocumentTitle().trim()
                : source.getFullName() + " - Professional Profile";
        String theme = req != null && req.getTheme() != null && !req.getTheme().isBlank()
                ? req.getTheme().trim().toUpperCase(Locale.ROOT)
                : "EXECUTIVE_LIGHT";
        String pageFormat = req != null && req.getPageFormat() != null && !req.getPageFormat().isBlank()
                ? req.getPageFormat().trim().toUpperCase(Locale.ROOT)
                : "A4";
        boolean includeBranding = req == null || !Boolean.FALSE.equals(req.getIncludeOrgBranding());

        byte[] pdfBytes = ProfilePdfGenerator.generateDetailedDocumentPdf(docData, title, theme, pageFormat, includeBranding);
        UUID docId = UUID.randomUUID();
        String storageKey = buildRelativeStorageKey(ctx.organization().getId(), ctx.user().getId(), "doc-" + docId + ".pdf");
        writePrivateAsset(storageKey, pdfBytes);

        ProfileShareDocument doc = documentRepository.save(ProfileShareDocument.builder()
                .id(docId)
                .organization(ctx.organization())
                .user(ctx.user())
                .documentType("DETAILED_PROFILE_PDF")
                .documentTitle(title)
                .theme(theme)
                .pageFormat(pageFormat)
                .fileStorageKey(storageKey)
                .fileSizeBytes((long) pdfBytes.length)
                .selectedFields(String.join(",", selected))
                .profileSnapshot(serializeJson(docData))
                .generatedBy(ctx.user())
                .status("ACTIVE")
                .build());

        recordHistory(ctx, null, doc, null, "DOCUMENT_PDF", "DOWNLOAD_READY",
                "Personal download", null, "Generated Detailed Profile Document (" + title + ")");

        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(),
                "PROFILE_DOCUMENT_GENERATED", "PROFILE_SHARE_DOCUMENT", doc.getId(),
                null, Map.of("title", title, "fields", selected),
                "Generated sharable Detailed Profile Document PDF");

        return toDocResponse(doc);
    }

    @Transactional
    public GeneratedCardResponseDTO generateCard(ProfileCardRequestDTO req, String baseUrl) {
        AccessContext ctx = requireShareAuthority();
        ProfileSnapshotData source = buildApprovedSnapshotForCurrentUser(ctx);
        List<String> selected = normalizeCardFields(req != null ? req.getSelectedFields() : null);
        ProfileSnapshotData cardData = filterForCard(source, selected);

        String template = req != null && req.getDesignTemplate() != null && !req.getDesignTemplate().isBlank()
                ? req.getDesignTemplate().trim().toUpperCase(Locale.ROOT)
                : "BRICK_LIME";
        boolean includeBranding = req == null || !Boolean.FALSE.equals(req.getIncludeBrickBranding());
        boolean includeQr = selected.contains("QR_CODE");
        String qrUrl = includeQr
                ? (req != null && req.getQrTargetUrl() != null && !req.getQrTargetUrl().isBlank()
                        ? req.getQrTargetUrl().trim()
                        : normalizeBaseUrl(baseUrl) + "/profile")
                : null;

        byte[] pngBytes = ProfileCardGenerator.generateCardPng(cardData, template, qrUrl, includeBranding);
        byte[] pdfBytes = ProfilePdfGenerator.generateCardPdf(cardData, template, qrUrl, includeBranding);

        UUID cardId = UUID.randomUUID();
        String pngKey = buildRelativeStorageKey(ctx.organization().getId(), ctx.user().getId(), "card-" + cardId + ".png");
        String pdfKey = buildRelativeStorageKey(ctx.organization().getId(), ctx.user().getId(), "card-" + cardId + ".pdf");
        writePrivateAsset(pngKey, pngBytes);
        writePrivateAsset(pdfKey, pdfBytes);

        ProfileShareCard card = cardRepository.save(ProfileShareCard.builder()
                .id(cardId)
                .organization(ctx.organization())
                .user(ctx.user())
                .cardImageStorageKey(pngKey)
                .cardPdfStorageKey(pdfKey)
                .selectedFields(String.join(",", selected))
                .designTemplate(template)
                .profileSnapshot(serializeJson(cardData))
                .qrTargetUrl(qrUrl)
                .status("ACTIVE")
                .build());

        recordHistory(ctx, null, null, card, "PROFILE_CARD", "DOWNLOAD_READY",
                "Personal download", null, "Generated Digital Profile Card (" + template + ")");

        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(),
                "PROFILE_CARD_GENERATED", "PROFILE_SHARE_CARD", card.getId(),
                null, Map.of("template", template, "fields", selected),
                "Generated sharable Digital Profile Card (PNG & PDF)");

        return toCardResponse(card, qrUrl);
    }

    @Transactional
    public ProfileShareBundleResponseDTO createShareBundle(CreateShareLinkRequestDTO req, String baseUrl) {
        AccessContext ctx = requireShareAuthority();
        requireCanShareExternal(ctx);

        boolean wantDoc = req == null || Boolean.TRUE.equals(req.getIncludeDocument());
        boolean wantCard = req == null || Boolean.TRUE.equals(req.getIncludeCard());
        if (!wantDoc && !wantCard && req.getExistingDocumentId() == null && req.getExistingCardId() == null) {
            throw new BadRequestException("Select at least one output (Detailed Profile Document or Digital Profile Card).");
        }

        String rawToken = generateSecureToken();
        String tokenHash = sha256Hex(rawToken);
        String shareUrl = normalizeBaseUrl(baseUrl) + "/shared/profile/" + rawToken;

        ProfileSnapshotData source = buildApprovedSnapshotForCurrentUser(ctx);
        List<String> docFields = normalizeDocFields(req != null ? req.getDocumentFields() : null);
        List<String> cardFields = normalizeCardFields(req != null ? req.getCardFields() : null);

        ProfileShareDocument doc = null;
        if (req != null && req.getExistingDocumentId() != null) {
            doc = documentRepository.findByIdAndOrganizationIdAndUserId(
                            req.getExistingDocumentId(), ctx.organization().getId(), ctx.user().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Generated document not found."));
        } else if (wantDoc) {
            ProfileDocumentRequestDTO docReq = new ProfileDocumentRequestDTO(
                    req != null ? req.getDocumentTitle() : null,
                    req != null ? req.getDocumentTheme() : null,
                    req != null ? req.getPageFormat() : null,
                    docFields,
                    true);
            GeneratedDocumentResponseDTO genDoc = generateDocument(docReq);
            doc = documentRepository.findById(genDoc.getId()).orElse(null);
        }

        ProfileShareCard card = null;
        if (req != null && req.getExistingCardId() != null) {
            card = cardRepository.findByIdAndOrganizationIdAndUserId(
                            req.getExistingCardId(), ctx.organization().getId(), ctx.user().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Generated card not found."));
        } else if (wantCard) {
            ProfileCardRequestDTO cardReq = new ProfileCardRequestDTO(
                    req != null ? req.getCardTemplate() : null,
                    cardFields,
                    shareUrl,
                    true);
            GeneratedCardResponseDTO genCard = generateCard(cardReq, baseUrl);
            card = cardRepository.findById(genCard.getId()).orElse(null);
        }

        String accessType = req != null && "SPECIFIC_RECIPIENTS".equalsIgnoreCase(req.getAccessType())
                ? "SPECIFIC_RECIPIENTS" : "ANYONE_WITH_LINK";
        List<String> recipients = normalizeRecipientEmails(req != null ? req.getRecipientEmails() : null);
        if ("SPECIFIC_RECIPIENTS".equals(accessType) && recipients.isEmpty()) {
            throw new BadRequestException("Specify at least one authorized recipient email address for restricted links.");
        }

        Instant expiryAt = resolveExpiry(req != null ? req.getExpiryPreset() : null, req != null ? req.getCustomExpiryAt() : null);
        String passwordHash = (req != null && req.getPassword() != null && !req.getPassword().isBlank())
                ? passwordEncoder.encode(req.getPassword().trim()) : null;
        boolean allowDownload = req == null || req.getAllowDownload() == null || Boolean.TRUE.equals(req.getAllowDownload());
        String profileMode = (req != null && "LIVE".equalsIgnoreCase(req.getProfileMode())) ? "LIVE" : "SNAPSHOT";

        ProfileSnapshotData linkSnapshot = ProfileSnapshotData.builder()
                .fullName(source.getFullName())
                .initials(source.getInitials())
                .avatarUrl(source.getAvatarUrl())
                .jobTitle(source.getJobTitle())
                .departmentName(source.getDepartmentName())
                .organizationName(source.getOrganizationName())
                .accountStatus(source.getAccountStatus())
                .professionalSummary(source.getProfessionalSummary())
                .workEmail(source.getWorkEmail())
                .phoneNumber(source.getPhoneNumber())
                .workLocation(source.getWorkLocation())
                .timezone(source.getTimezone())
                .employmentType(source.getEmploymentType())
                .joiningDate(source.getJoiningDate())
                .accessRoleName(source.getAccessRoleName())
                .teamResponsibility(source.getTeamResponsibility())
                .reportingManagerName(source.getReportingManagerName())
                .websiteOrLinkedIn(source.getWebsiteOrLinkedIn())
                .skills(source.getSkills())
                .certifications(source.getCertifications())
                .achievements(source.getAchievements())
                .totalProjects(source.getTotalProjects())
                .completedProjects(source.getCompletedProjects())
                .completedTasks(source.getCompletedTasks())
                .onTimeDeliveryPercent(source.getOnTimeDeliveryPercent())
                .avgTaskCompletionTime(source.getAvgTaskCompletionTime())
                .build();

        ProfileShareLink link = linkRepository.save(ProfileShareLink.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .user(ctx.user())
                .shareTokenHash(tokenHash)
                .shareTokenPreview("brk_..." + rawToken.substring(Math.max(0, rawToken.length() - 6)))
                .document(doc)
                .card(card)
                .accessType(accessType)
                .expiryAt(expiryAt)
                .passwordHash(passwordHash)
                .allowDownload(allowDownload)
                .profileMode(profileMode)
                .selectedDocFields(String.join(",", docFields))
                .selectedCardFields(String.join(",", cardFields))
                .snapshotJson(serializeJson(linkSnapshot))
                .status("ACTIVE")
                .build());

        for (String email : recipients) {
            recipientRepository.save(ProfileShareRecipient.builder()
                    .id(UUID.randomUUID())
                    .shareLink(link)
                    .recipientEmail(email)
                    .deliveredVia("LINK")
                    .build());
        }

        String itemLabel = (doc != null && card != null) ? "DOCUMENT & CARD"
                : (doc != null ? "DETAILED_DOCUMENT" : "PROFILE_CARD");
        String recipientSummary = recipients.isEmpty() ? "Anyone with link" : String.join(", ", recipients);
        recordHistory(ctx, link, doc, card, itemLabel, "SECURE_LINK", recipientSummary, expiryAt,
                "Created secure " + profileMode.toLowerCase(Locale.ROOT) + " profile share link");

        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(),
                "PROFILE_SHARE_LINK_CREATED", "PROFILE_SHARE_LINK", link.getId(),
                null, Map.of("accessType", accessType, "mode", profileMode, "expiryAt", expiryAt.toString()),
                "Created external profile share link");

        return ProfileShareBundleResponseDTO.builder()
                .document(doc != null ? toDocResponse(doc) : null)
                .card(card != null ? toCardResponse(card, shareUrl) : null)
                .shareLink(toLinkDto(link, shareUrl, recipients))
                .build();
    }

    @Transactional
    public ProfileShareEmailResponseDTO shareByEmail(ProfileShareEmailRequestDTO req, String baseUrl) {
        AccessContext ctx = requireShareAuthority();
        requireCanShareExternal(ctx);
        if (req == null || req.getRecipientEmail() == null || !req.getRecipientEmail().contains("@")) {
            throw new BadRequestException("Valid recipient email address is required.");
        }
        String recipientEmail = req.getRecipientEmail().trim().toLowerCase(Locale.ROOT);

        CreateShareLinkRequestDTO bundleReq = new CreateShareLinkRequestDTO();
        bundleReq.setIncludeDocument(req.getIncludeDocument() == null || Boolean.TRUE.equals(req.getIncludeDocument()));
        bundleReq.setIncludeCard(req.getIncludeCard() == null || Boolean.TRUE.equals(req.getIncludeCard()));
        bundleReq.setDocumentFields(req.getDocumentFields());
        bundleReq.setCardFields(req.getCardFields());
        bundleReq.setDocumentTheme(req.getDocumentTheme());
        bundleReq.setCardTemplate(req.getCardTemplate());
        bundleReq.setAccessType("SPECIFIC_RECIPIENTS");
        bundleReq.setRecipientEmails(List.of(recipientEmail));
        bundleReq.setExpiryPreset("7_DAYS");
        bundleReq.setAllowDownload(req.getAllowDownload() == null || Boolean.TRUE.equals(req.getAllowDownload()));
        bundleReq.setProfileMode("SNAPSHOT");

        ProfileShareBundleResponseDTO bundle = createShareBundle(bundleReq, baseUrl);
        ProfileShareLink link = linkRepository.findById(bundle.getShareLink().getId()).orElseThrow();
        List<ProfileShareRecipient> recips = recipientRepository.findByShareLinkIdOrderByCreatedAtAsc(link.getId());
        for (ProfileShareRecipient r : recips) {
            r.setRecipientName(req.getRecipientName());
            r.setInviteMessage(req.getMessage());
            r.setDeliveredVia("EMAIL");
        }
        recipientRepository.saveAll(recips);

        String subject = ctx.user().getFullName() + " shared their BRICK professional profile with you";
        boolean mailSent = false;
        String deliveryStatus = "NOT_CONFIGURED";
        try {
            Class<?> mailSenderClass = Class.forName("org.springframework.mail.javamail.JavaMailSender");
            Object mailSender = applicationContext.getBeanProvider(mailSenderClass).getIfAvailable();
            if (mailSender != null) {
                Class<?> msgClass = Class.forName("org.springframework.mail.SimpleMailMessage");
                Object msg = msgClass.getDeclaredConstructor().newInstance();
                msgClass.getMethod("setFrom", String.class).invoke(msg, fromAddress);
                msgClass.getMethod("setTo", String[].class).invoke(msg, (Object) new String[]{recipientEmail});
                msgClass.getMethod("setSubject", String.class).invoke(msg, subject);
                String body = "Hello" + (req.getRecipientName() != null && !req.getRecipientName().isBlank() ? " " + req.getRecipientName().trim() : "")
                        + ",\n\n" + ctx.user().getFullName() + " shared their BRICK professional profile with you."
                        + (req.getMessage() != null && !req.getMessage().isBlank() ? "\n\nMessage:\n" + req.getMessage().trim() : "")
                        + "\n\nView profile:\n" + bundle.getShareLink().getShareUrl();
                msgClass.getMethod("setText", String.class).invoke(msg, body);
                mailSenderClass.getMethod("send", msgClass).invoke(mailSender, msg);
                mailSent = true;
                deliveryStatus = "SENT";
            } else {
                log.info("[PROFILE SHARE EMAIL] No JavaMailSender configured; generated share link for {}", recipientEmail);
            }
        } catch (ClassNotFoundException ignored) {
            log.info("[PROFILE SHARE EMAIL] Mail transport unavailable; generated share link for {}", recipientEmail);
        } catch (Exception ex) {
            deliveryStatus = "FAILED";
            log.warn("[PROFILE SHARE EMAIL] Delivery failed for {}: {}", recipientEmail, ex.getMessage());
        }

        recordHistory(ctx, link, link.getDocument(), link.getCard(),
                (link.getDocument() != null && link.getCard() != null) ? "DOCUMENT & CARD" : (link.getDocument() != null ? "DETAILED_DOCUMENT" : "PROFILE_CARD"),
                "EMAIL", recipientEmail, link.getExpiryAt(),
                mailSent ? "Sent profile share invitation by email" : "Prepared profile share link (" + deliveryStatus + ")");

        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(),
                "PROFILE_SHARED_EMAIL", "PROFILE_SHARE_LINK", link.getId(),
                null, Map.of("recipientEmail", recipientEmail, "deliveryStatus", deliveryStatus),
                "Shared profile with " + recipientEmail);

        return ProfileShareEmailResponseDTO.builder()
                .sent(mailSent)
                .deliveryStatus(deliveryStatus)
                .recipientEmail(recipientEmail)
                .shareUrl(bundle.getShareLink().getShareUrl())
                .subject(subject)
                .sentAt(mailSent ? Instant.now() : null)
                .build();
    }

    @Transactional(readOnly = true)
    public BinaryAsset downloadOwnDocument(UUID docId) {
        AccessContext ctx = requireShareAuthority();
        ProfileShareDocument doc = documentRepository.findByIdAndOrganizationIdAndUserId(
                        docId, ctx.organization().getId(), ctx.user().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Generated profile document not found."));
        if ("DELETED".equalsIgnoreCase(doc.getStatus())) {
            throw new ResourceNotFoundException("This document has been deleted.");
        }
        byte[] bytes = readPrivateAsset(doc.getFileStorageKey());
        String slug = sanitizeFilename(doc.getDocumentTitle()) + ".pdf";
        return new BinaryAsset(bytes, slug, "application/pdf");
    }

    @Transactional(readOnly = true)
    public BinaryAsset downloadOwnCardAsset(UUID cardId, String format) {
        AccessContext ctx = requireShareAuthority();
        ProfileShareCard card = cardRepository.findByIdAndOrganizationIdAndUserId(
                        cardId, ctx.organization().getId(), ctx.user().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Generated profile card not found."));
        if ("DELETED".equalsIgnoreCase(card.getStatus())) {
            throw new ResourceNotFoundException("This profile card has been deleted.");
        }
        boolean pdf = "pdf".equalsIgnoreCase(format);
        byte[] bytes = readPrivateAsset(pdf ? card.getCardPdfStorageKey() : card.getCardImageStorageKey());
        return new BinaryAsset(bytes, pdf ? "brick-profile-card.pdf" : "brick-profile-card.png",
                pdf ? "application/pdf" : "image/png");
    }

    @Transactional(readOnly = true)
    public List<ProfileShareLinkDTO> listShareLinks(String baseUrl) {
        AccessContext ctx = requireShareAuthority();
        List<ProfileShareLink> links = linkRepository.findDetailedByOrgAndUser(ctx.organization().getId(), ctx.user().getId());
        Instant now = Instant.now();
        return links.stream().map(l -> {
            String effectiveStatus = computeEffectiveStatus(l, now);
            List<String> recips = recipientRepository.findByShareLinkIdOrderByCreatedAtAsc(l.getId())
                    .stream().map(ProfileShareRecipient::getRecipientEmail).toList();
            ProfileShareLinkDTO dto = toLinkDto(l, null, recips);
            dto.setStatus(effectiveStatus);
            return dto;
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<ProfileShareHistoryDTO> listShareHistory() {
        AccessContext ctx = requireShareAuthority();
        return historyRepository.findByOrganizationIdAndUserIdOrderByCreatedAtDesc(
                        ctx.organization().getId(), ctx.user().getId())
                .stream()
                .map(h -> ProfileShareHistoryDTO.builder()
                        .id(h.getId())
                        .shareLinkId(h.getShareLink() != null ? h.getShareLink().getId() : null)
                        .documentId(h.getDocument() != null ? h.getDocument().getId() : null)
                        .cardId(h.getCard() != null ? h.getCard().getId() : null)
                        .sharedItemType(h.getSharedItemType())
                        .shareMethod(h.getShareMethod())
                        .recipientSummary(h.getRecipientSummary())
                        .expiryAt(h.getExpiryAt())
                        .status(h.getStatus())
                        .details(h.getDetails())
                        .createdAt(h.getCreatedAt())
                        .build())
                .toList();
    }

    @Transactional
    public ProfileShareLinkDTO revokeShareLink(UUID linkId) {
        AccessContext ctx = requireShareAuthority();
        ProfileShareLink link = linkRepository.findByIdAndOrganizationIdAndUserId(
                        linkId, ctx.organization().getId(), ctx.user().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Share link not found."));
        if (!"REVOKED".equalsIgnoreCase(link.getStatus())) {
            link.setStatus("REVOKED");
            link.setRevokedAt(Instant.now());
            link.setRevokedBy(ctx.user());
            linkRepository.save(link);

            recordHistory(ctx, link, link.getDocument(), link.getCard(), "SHARE_LINK", "REVOKE",
                    link.getShareTokenPreview(), link.getExpiryAt(), "Share link revoked by owner");
            auditLogService.record(ctx.organization(), ctx.user(), ctx.role(),
                    "PROFILE_SHARE_LINK_REVOKED", "PROFILE_SHARE_LINK", link.getId(),
                    Map.of("status", "ACTIVE"), Map.of("status", "REVOKED"),
                    "Revoked external profile share link");
        }
        List<String> recips = recipientRepository.findByShareLinkIdOrderByCreatedAtAsc(link.getId())
                .stream().map(ProfileShareRecipient::getRecipientEmail).toList();
        return toLinkDto(link, null, recips);
    }

    @Transactional
    public ProfileShareLinkDTO extendShareLink(UUID linkId, ExtendLinkExpiryRequestDTO req) {
        AccessContext ctx = requireShareAuthority();
        ProfileShareLink link = linkRepository.findByIdAndOrganizationIdAndUserId(
                        linkId, ctx.organization().getId(), ctx.user().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Share link not found."));
        if ("REVOKED".equalsIgnoreCase(link.getStatus())) {
            throw new BadRequestException("Revoked share links cannot be extended.");
        }
        Instant nextExpiry = req != null && req.getCustomExpiryAt() != null
                ? req.getCustomExpiryAt()
                : Instant.now().plus(req != null && req.getExtendDays() != null ? Math.max(1, Math.min(90, req.getExtendDays())) : 7, ChronoUnit.DAYS);
        if (nextExpiry.isBefore(Instant.now())) {
            throw new BadRequestException("New expiry date must be in the future.");
        }
        link.setExpiryAt(nextExpiry);
        link.setStatus("ACTIVE");
        linkRepository.save(link);
        auditLogService.record(ctx.organization(), ctx.user(), ctx.role(),
                "PROFILE_SHARE_LINK_EXTENDED", "PROFILE_SHARE_LINK", link.getId(),
                null, Map.of("expiryAt", nextExpiry.toString()),
                "Extended profile share link expiry");
        List<String> recips = recipientRepository.findByShareLinkIdOrderByCreatedAtAsc(link.getId())
                .stream().map(ProfileShareRecipient::getRecipientEmail).toList();
        return toLinkDto(link, null, recips);
    }

    // -------------------------------------------------------------------------
    // Public Recipient Viewer (/api/shared/profile/{token})
    // -------------------------------------------------------------------------

    @Transactional
    public PublicSharedProfileDTO getPublicSharedProfile(String rawToken, String baseUrl) {
        return evaluatePublicAccess(rawToken, null, null, baseUrl, true);
    }

    @Transactional
    public PublicSharedProfileDTO verifyPublicSharedProfile(String rawToken, VerifyShareAccessRequestDTO req, String baseUrl) {
        return evaluatePublicAccess(rawToken, req != null ? req.getPassword() : null,
                req != null ? req.getRecipientEmail() : null, baseUrl, true);
    }

    @Transactional
    public BinaryAsset downloadPublicSharedOutput(
            String rawToken,
            String type,
            String format,
            String password,
            String recipientEmail) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new BadRequestException("Share token is required.");
        }
        String hash = sha256Hex(rawToken.trim());
        ProfileShareLink link = linkRepository.findDetailedByShareTokenHash(hash)
                .orElseThrow(() -> new ResourceNotFoundException("Shared profile link not found."));

        String status = computeEffectiveStatus(link, Instant.now());
        if (!"ACTIVE".equals(status) || !isOwnerAccountActive(link)) {
            throw new ForbiddenException("This shared profile link is unavailable or expired.");
        }
        if (!Boolean.TRUE.equals(link.getAllowDownload())) {
            throw new ForbiddenException("Downloads are disabled by the profile owner for this shared link.");
        }
        verifyCredentialsIfRequired(link, password, recipientEmail);

        ProfileSnapshotData source = resolveSnapshotOrLiveData(link);
        byte[] bytes;
        String filename;
        String contentType;

        if ("card".equalsIgnoreCase(type)) {
            List<String> cFields = parseCommaList(link.getSelectedCardFields(), DEFAULT_CARD_FIELDS);
            ProfileSnapshotData cardData = filterForCard(source, cFields);
            String tpl = link.getCard() != null ? link.getCard().getDesignTemplate() : "BRICK_LIME";
            boolean pdf = "pdf".equalsIgnoreCase(format);
            if ("SNAPSHOT".equalsIgnoreCase(link.getProfileMode()) && link.getCard() != null
                    && "ACTIVE".equalsIgnoreCase(link.getCard().getStatus())) {
                bytes = readPrivateAsset(pdf ? link.getCard().getCardPdfStorageKey() : link.getCard().getCardImageStorageKey());
            } else {
                bytes = pdf
                        ? ProfilePdfGenerator.generateCardPdf(cardData, tpl, null, true)
                        : ProfileCardGenerator.generateCardPng(cardData, tpl, null, true);
            }
            filename = sanitizeFilename(cardData.getFullName()) + "-profile-card." + (pdf ? "pdf" : "png");
            contentType = pdf ? "application/pdf" : "image/png";
        } else {
            List<String> dFields = parseCommaList(link.getSelectedDocFields(), DEFAULT_DOC_FIELDS);
            ProfileSnapshotData docData = filterForDocument(source, dFields);
            String title = link.getDocument() != null ? link.getDocument().getDocumentTitle() : (docData.getFullName() + " - Professional Profile");
            String theme = link.getDocument() != null ? link.getDocument().getTheme() : "EXECUTIVE_LIGHT";
            String pageFmt = link.getDocument() != null ? link.getDocument().getPageFormat() : "A4";
            if ("SNAPSHOT".equalsIgnoreCase(link.getProfileMode()) && link.getDocument() != null
                    && "ACTIVE".equalsIgnoreCase(link.getDocument().getStatus())) {
                bytes = readPrivateAsset(link.getDocument().getFileStorageKey());
            } else {
                bytes = ProfilePdfGenerator.generateDetailedDocumentPdf(docData, title, theme, pageFmt, true);
            }
            filename = sanitizeFilename(title) + ".pdf";
            contentType = "application/pdf";
        }

        link.setDownloadCount((link.getDownloadCount() != null ? link.getDownloadCount() : 0) + 1);
        linkRepository.save(link);
        return new BinaryAsset(bytes, filename, contentType);
    }

    private PublicSharedProfileDTO evaluatePublicAccess(
            String rawToken, String password, String recipientEmail, String baseUrl, boolean countOpen) {
        if (rawToken == null || rawToken.isBlank()) {
            return PublicSharedProfileDTO.builder().status("UNAVAILABLE").build();
        }
        String hash = sha256Hex(rawToken.trim());
        Optional<ProfileShareLink> opt = linkRepository.findDetailedByShareTokenHash(hash);
        if (opt.isEmpty()) {
            return PublicSharedProfileDTO.builder().status("UNAVAILABLE").build();
        }
        ProfileShareLink link = opt.get();
        if ("REVOKED".equalsIgnoreCase(link.getStatus())) {
            return PublicSharedProfileDTO.builder().status("REVOKED").build();
        }
        if (link.getExpiryAt() != null && link.getExpiryAt().isBefore(Instant.now())) {
            return PublicSharedProfileDTO.builder().status("EXPIRED").expiryAt(link.getExpiryAt()).build();
        }
        if (!isOwnerAccountActive(link)) {
            return PublicSharedProfileDTO.builder().status("UNAVAILABLE").build();
        }

        boolean needsPassword = link.getPasswordHash() != null && !link.getPasswordHash().isBlank();
        boolean needsRecipient = "SPECIFIC_RECIPIENTS".equalsIgnoreCase(link.getAccessType());

        if (needsPassword && (password == null || password.isBlank() || !passwordEncoder.matches(password.trim(), link.getPasswordHash()))) {
            return PublicSharedProfileDTO.builder()
                    .status("PASSWORD_REQUIRED")
                    .passwordRequired(true)
                    .recipientVerificationRequired(needsRecipient)
                    .expiryAt(link.getExpiryAt())
                    .build();
        }
        if (needsRecipient) {
            boolean emailOk = recipientEmail != null && !recipientEmail.isBlank()
                    && recipientRepository.existsByShareLinkIdAndRecipientEmailIgnoreCase(link.getId(), recipientEmail.trim());
            if (!emailOk) {
                return PublicSharedProfileDTO.builder()
                        .status("RECIPIENT_REQUIRED")
                        .passwordRequired(needsPassword)
                        .recipientVerificationRequired(true)
                        .expiryAt(link.getExpiryAt())
                        .build();
            }
        }

        if (countOpen) {
            Instant now = Instant.now();
            if (link.getFirstOpenedAt() == null) link.setFirstOpenedAt(now);
            link.setLastOpenedAt(now);
            link.setOpenCount((link.getOpenCount() != null ? link.getOpenCount() : 0) + 1);
            linkRepository.save(link);
        }

        ProfileSnapshotData source = resolveSnapshotOrLiveData(link);
        List<String> dFields = parseCommaList(link.getSelectedDocFields(), DEFAULT_DOC_FIELDS);
        List<String> cFields = parseCommaList(link.getSelectedCardFields(), DEFAULT_CARD_FIELDS);

        String shareUrl = normalizeBaseUrl(baseUrl) + "/shared/profile/" + rawToken.trim();
        boolean allowDl = Boolean.TRUE.equals(link.getAllowDownload());
        String baseDl = "/api/shared/profile/" + rawToken.trim() + "/download";

        return PublicSharedProfileDTO.builder()
                .status("ACTIVE")
                .passwordRequired(false)
                .recipientVerificationRequired(false)
                .allowDownload(allowDl)
                .profileMode(link.getProfileMode())
                .generatedAt(link.getCreatedAt())
                .expiryAt(link.getExpiryAt())
                .hasDocument(link.getDocument() != null || !dFields.isEmpty())
                .hasCard(link.getCard() != null || !cFields.isEmpty())
                .cardTemplate(link.getCard() != null ? link.getCard().getDesignTemplate() : "BRICK_LIME")
                .documentTheme(link.getDocument() != null ? link.getDocument().getTheme() : "EXECUTIVE_LIGHT")
                .documentProfile(filterForDocument(source, dFields))
                .cardProfile(filterForCard(source, cFields))
                .documentDownloadUrl(allowDl ? baseDl + "?type=document&format=pdf" : null)
                .cardPngDownloadUrl(allowDl ? baseDl + "?type=card&format=png" : null)
                .cardPdfDownloadUrl(allowDl ? baseDl + "?type=card&format=pdf" : null)
                .qrSvg(cFields.contains("QR_CODE") ? QrCodeGenerator.renderSvg(shareUrl, 132) : null)
                .shareUrl(shareUrl)
                .build();
    }

    private void verifyCredentialsIfRequired(ProfileShareLink link, String password, String recipientEmail) {
        if (link.getPasswordHash() != null && !link.getPasswordHash().isBlank()) {
            if (password == null || !passwordEncoder.matches(password.trim(), link.getPasswordHash())) {
                throw new ForbiddenException("Password verification is required to download.");
            }
        }
        if ("SPECIFIC_RECIPIENTS".equalsIgnoreCase(link.getAccessType())) {
            if (recipientEmail == null || !recipientRepository.existsByShareLinkIdAndRecipientEmailIgnoreCase(
                    link.getId(), recipientEmail.trim())) {
                throw new ForbiddenException("Authorized recipient email verification is required to download.");
            }
        }
    }

    // -------------------------------------------------------------------------
    // Profile Snapshot & Field Filtering
    // -------------------------------------------------------------------------

    private ProfileSnapshotData buildApprovedSnapshotForCurrentUser(AccessContext ctx) {
        MyProfileDto mp = myProfileService.getMyProfile();
        return assembleSnapshotFromEntities(ctx.organization(), ctx.user(), mp);
    }

    private ProfileSnapshotData resolveSnapshotOrLiveData(ProfileShareLink link) {
        if ("LIVE".equalsIgnoreCase(link.getProfileMode())) {
            return assembleSnapshotFromEntities(link.getOrganization(), link.getUser(), null);
        }
        try {
            return JSON.readValue(link.getSnapshotJson(), ProfileSnapshotData.class);
        } catch (Exception ex) {
            return assembleSnapshotFromEntities(link.getOrganization(), link.getUser(), null);
        }
    }

    private ProfileSnapshotData assembleSnapshotFromEntities(Organization org, User user, MyProfileDto optionalMyProfile) {
        UserProfile up = userProfileRepository.findByUserId(user.getId()).orElse(null);
        Employee emp = employeeRepository.findByOrganizationIdAndUserId(org.getId(), user.getId()).orElse(null);

        String fullName = optionalMyProfile != null ? optionalMyProfile.getFullName() : user.getFullName();
        String initials = optionalMyProfile != null ? optionalMyProfile.getInitials() : OrganizationAccessService.computeInitials(fullName);
        String avatarUrl = firstNonBlank(optionalMyProfile != null ? optionalMyProfile.getAvatarUrl() : null,
                up != null ? up.getAvatarUrl() : null, emp != null ? emp.getAvatarUrl() : null);
        String jobTitle = firstNonBlank(optionalMyProfile != null ? optionalMyProfile.getJobTitle() : null,
                emp != null ? emp.getJobTitle() : null, up != null ? up.getJobTitle() : null);
        String deptName = firstNonBlank(optionalMyProfile != null ? optionalMyProfile.getDepartmentName() : null,
                emp != null && emp.getDepartment() != null ? emp.getDepartment().getName() : null,
                emp != null ? emp.getDepartmentName() : null);
        String summary = firstNonBlank(optionalMyProfile != null ? optionalMyProfile.getBio() : null,
                up != null ? up.getBio() : null, emp != null ? emp.getDetailedBio() : null,
                emp != null ? emp.getShortBio() : null);
        String phone = firstNonBlank(optionalMyProfile != null ? optionalMyProfile.getPhoneNumber() : null,
                up != null ? up.getPhoneNumber() : null, emp != null ? emp.getPhone() : null);
        String location = firstNonBlank(optionalMyProfile != null ? optionalMyProfile.getWorkLocation() : null,
                emp != null ? emp.getWorkLocation() : null);
        String timezone = optionalMyProfile != null ? optionalMyProfile.getTimezone()
                : userPreferenceRepository.findByUserId(user.getId()).map(p -> p.getTimezone()).orElse(null);
        String empType = firstNonBlank(optionalMyProfile != null ? optionalMyProfile.getEmploymentType() : null,
                emp != null ? emp.getEmploymentType() : null);
        LocalDate joiningLocalDate = optionalMyProfile != null && optionalMyProfile.getJoiningDate() != null
                ? optionalMyProfile.getJoiningDate()
                : (emp != null ? emp.getJoiningDate() : null);
        String joiningDate = joiningLocalDate != null ? joiningLocalDate.format(JOIN_FMT) : null;
        String experienceLabel = formatExperienceLabel(joiningLocalDate, empType);

        String teamResp = null;
        if (optionalMyProfile != null && optionalMyProfile.getTeams() != null && !optionalMyProfile.getTeams().isEmpty()) {
            teamResp = optionalMyProfile.getTeams().stream().map(TeamMembershipSummaryDto::getTeamName).distinct()
                    .reduce((a, b) -> a + ", " + b).orElse(null);
        } else if (emp != null) {
            List<TeamMember> activeTeams = teamMemberRepository.findActiveByOrganizationIdAndEmployeeId(org.getId(), emp.getId());
            teamResp = activeTeams.stream()
                    .map(tm -> tm.getTeam() != null ? tm.getTeam().getName() : null)
                    .filter(Objects::nonNull)
                    .distinct()
                    .reduce((a, b) -> a + ", " + b)
                    .orElse(null);
        }

        List<String> skills = userSkillRepository.findByUserIdOrderByCreatedAtAsc(user.getId())
                .stream().map(UserSkill::getSkillName).filter(Objects::nonNull).toList();
        List<String> certs = userCertificationRepository.findByUserIdOrderByIssuedDateDescCreatedAtDesc(user.getId())
                .stream().map(c -> c.getIssuingOrganization() != null && !c.getIssuingOrganization().isBlank()
                        ? c.getName() + " (" + c.getIssuingOrganization() + ")" : c.getName())
                .toList();

        List<String> achievements = new ArrayList<>();
        List<Project> userProjects = projectRepository.findByOrganizationIdWithDetails(org.getId());
        int liveTotalProjects = 0;
        int liveCompletedProjects = 0;
        for (Project p : userProjects) {
            boolean memberOrOwner = (p.getOwner() != null && Objects.equals(p.getOwner().getId(), user.getId()))
                    || projectMemberRepository.existsByProjectIdAndUserId(p.getId(), user.getId());
            if (memberOrOwner) {
                liveTotalProjects++;
                if (p.getStatus() == ProjectStatus.COMPLETED) {
                    liveCompletedProjects++;
                    achievements.add("Completed project: " + p.getName());
                }
            }
        }

        WorkSummaryDto ws = optionalMyProfile != null ? optionalMyProfile.getWorkSummary() : null;
        Integer totalProjects = ws != null ? (int) ws.getTotalProjects() : liveTotalProjects;
        Integer completedProjects = ws != null ? (int) ws.getCompletedProjects() : liveCompletedProjects;
        Integer completedTasks = ws != null ? (int) ws.getCompletedTasks()
                : (int) taskRepository.countByOrganizationIdAndAssigneeIdAndStatusIn(org.getId(), user.getId(), List.of(TaskStatus.COMPLETED));
        Integer onTimePct = (ws != null && ws.getOnTimeCompletionRate() != null) ? (int) Math.round(ws.getOnTimeCompletionRate()) : null;
        String avgTime = ws != null ? ws.getAverageTaskCompletionLabel() : null;
        boolean personal = "PERSONAL".equalsIgnoreCase(org.getAccountType());
        String accessRoleName = personal ? null
                : (optionalMyProfile != null ? optionalMyProfile.getOperationalRoleLabel()
                : userRoleAssignmentRepository.findActiveByOrganizationIdAndUserId(org.getId(), user.getId()).stream()
                        .findFirst()
                        .map(a -> a.getRole() != null ? a.getRole().getName() : null)
                        .orElse(null));
        String effectiveJobTitle = personal && isInternalOwnerTitle(jobTitle) ? null : jobTitle;

        return ProfileSnapshotData.builder()
                .fullName(fullName)
                .initials(initials)
                .avatarUrl(avatarUrl)
                .jobTitle(effectiveJobTitle)
                .departmentName(personal || "Unassigned".equalsIgnoreCase(deptName) ? null : deptName)
                .organizationName(org.getName())
                .accountStatus(optionalMyProfile != null ? optionalMyProfile.getAccountStatus() : (emp != null ? emp.getStatus() : user.getStatus().name()))
                .professionalSummary(summary)
                .workEmail(user.getEmail())
                .phoneNumber(phone)
                .workLocation(location)
                .timezone(timezone)
                .employmentType(personal ? null : empType)
                .joiningDate(personal ? null : joiningDate)
                .experienceLabel(experienceLabel)
                .accessRoleName(accessRoleName)
                .teamResponsibility(personal ? null : teamResp)
                .reportingManagerName(personal ? null : (optionalMyProfile != null ? optionalMyProfile.getReportingManagerName()
                        : (emp != null ? emp.getReportingManagerName() : null)))
                .websiteOrLinkedIn(org.getWebsiteUrl())
                .skills(skills)
                .certifications(certs)
                .achievements(achievements)
                .totalProjects(totalProjects)
                .completedProjects(completedProjects)
                .completedTasks(completedTasks)
                .onTimeDeliveryPercent(onTimePct)
                .avgTaskCompletionTime(avgTime)
                .build();
    }

    private ProfileSnapshotData filterForDocument(ProfileSnapshotData s, List<String> fields) {
        Set<String> f = new HashSet<>(fields);
        return ProfileSnapshotData.builder()
                .fullName(s.getFullName())
                .initials(s.getInitials())
                .avatarUrl(f.contains("IDENTITY") ? s.getAvatarUrl() : null)
                .jobTitle(f.contains("JOB_TITLE") ? s.getJobTitle() : null)
                .professionalSummary(f.contains("SUMMARY") ? s.getProfessionalSummary() : null)
                .organizationName(f.contains("ORGANIZATION") ? s.getOrganizationName() : null)
                .departmentName(f.contains("DEPARTMENT") ? s.getDepartmentName() : null)
                .accountStatus(s.getAccountStatus())
                .workEmail(f.contains("EMAIL") ? s.getWorkEmail() : null)
                .phoneNumber(f.contains("PHONE") ? s.getPhoneNumber() : null)
                .workLocation(f.contains("LOCATION") ? s.getWorkLocation() : null)
                .websiteOrLinkedIn(f.contains("WEBSITE") ? s.getWebsiteOrLinkedIn() : null)
                .employmentType(f.contains("EMPLOYMENT") ? s.getEmploymentType() : null)
                .joiningDate(f.contains("EMPLOYMENT") ? s.getJoiningDate() : null)
                .accessRoleName(f.contains("HIERARCHY") ? s.getAccessRoleName() : null)
                .teamResponsibility(f.contains("HIERARCHY") ? s.getTeamResponsibility() : null)
                .reportingManagerName(f.contains("HIERARCHY") ? s.getReportingManagerName() : null)
                .skills(f.contains("SKILLS") ? s.getSkills() : List.of())
                .certifications(f.contains("SKILLS") ? s.getCertifications() : List.of())
                .totalProjects(f.contains("WORK_SUMMARY") ? s.getTotalProjects() : null)
                .completedProjects(f.contains("WORK_SUMMARY") ? s.getCompletedProjects() : null)
                .completedTasks(f.contains("WORK_SUMMARY") ? s.getCompletedTasks() : null)
                .onTimeDeliveryPercent(f.contains("WORK_SUMMARY") ? s.getOnTimeDeliveryPercent() : null)
                .avgTaskCompletionTime(f.contains("WORK_SUMMARY") ? s.getAvgTaskCompletionTime() : null)
                .achievements(f.contains("ACHIEVEMENTS") ? s.getAchievements() : List.of())
                .build();
    }

    private ProfileSnapshotData filterForCard(ProfileSnapshotData s, List<String> fields) {
        Set<String> f = new HashSet<>(fields);
        return ProfileSnapshotData.builder()
                .fullName(s.getFullName())
                .initials(s.getInitials())
                .avatarUrl(f.contains("PROFILE_PHOTO") ? s.getAvatarUrl() : null)
                .jobTitle(f.contains("JOB_TITLE") ? s.getJobTitle() : null)
                .organizationName(f.contains("ORGANIZATION") ? s.getOrganizationName() : null)
                .departmentName(f.contains("DEPARTMENT") ? s.getDepartmentName() : null)
                .experienceLabel(f.contains("EXPERIENCE") ? s.getExperienceLabel() : null)
                .joiningDate(f.contains("EXPERIENCE") ? s.getJoiningDate() : null)
                .employmentType(f.contains("EXPERIENCE") ? s.getEmploymentType() : null)
                .workEmail(f.contains("EMAIL") ? s.getWorkEmail() : null)
                .phoneNumber(f.contains("PHONE") ? s.getPhoneNumber() : null)
                .workLocation(f.contains("LOCATION") ? s.getWorkLocation() : null)
                .skills(f.contains("SKILLS") ? s.getSkills() : List.of())
                .professionalSummary(f.contains("SUMMARY") ? s.getProfessionalSummary() : null)
                .websiteOrLinkedIn(f.contains("WEBSITE") ? s.getWebsiteOrLinkedIn() : null)
                .build(); // Never puts internal access role/level on card by default
    }

    private static String formatExperienceLabel(LocalDate joiningDate, String employmentType) {
        String tenure = null;
        if (joiningDate != null) {
            LocalDate today = LocalDate.now();
            if (!joiningDate.isAfter(today)) {
                Period p = Period.between(joiningDate, today);
                int yrs = p.getYears();
                int mos = p.getMonths();
                if (yrs > 0 && mos > 0) {
                    tenure = yrs + (yrs == 1 ? " yr " : " yrs ") + mos + (mos == 1 ? " mo" : " mos");
                } else if (yrs > 0) {
                    tenure = yrs + (yrs == 1 ? " yr" : " yrs");
                } else if (mos > 0) {
                    tenure = mos + (mos == 1 ? " mo" : " mos");
                } else {
                    tenure = "Joined " + joiningDate.format(JOIN_FMT);
                }
            } else {
                tenure = "Joining " + joiningDate.format(JOIN_FMT);
            }
        }
        String cleanType = employmentType != null && !employmentType.isBlank() ? employmentType.trim() : null;
        if (tenure != null && cleanType != null) {
            return tenure + " · " + cleanType;
        }
        return tenure != null ? tenure : cleanType;
    }

    // -------------------------------------------------------------------------
    // Helpers, Security, File IO & Token Hashing
    // -------------------------------------------------------------------------

    private AccessContext requireShareAuthority() {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        if (ctx.employee() != null && ("SUSPENDED".equalsIgnoreCase(ctx.employee().getStatus())
                || "DEACTIVATED".equalsIgnoreCase(ctx.employee().getStatus()))) {
            throw new ForbiddenException("Profile sharing is disabled while your account is suspended or deactivated.");
        }
        return ctx;
    }

    private boolean canShareExternal(AccessContext ctx) {
        return true; // All active authenticated employees may share their own approved profile fields externally
    }

    private void requireCanShareExternal(AccessContext ctx) {
        if (!canShareExternal(ctx)) {
            throw new ForbiddenException("You do not have external profile sharing permission.");
        }
    }

    private boolean isOwnerAccountActive(ProfileShareLink link) {
        if (link.getUser() == null || link.getUser().getStatus() != UserStatus.ACTIVE) {
            return false;
        }
        Optional<OrganizationMembership> mOpt = membershipRepository.findByOrganizationIdAndUserId(
                link.getOrganization().getId(), link.getUser().getId());
        if (mOpt.isEmpty() || mOpt.get().getStatus() != MembershipStatus.ACTIVE) {
            return false;
        }
        Optional<Employee> empOpt = employeeRepository.findByOrganizationIdAndUserId(
                link.getOrganization().getId(), link.getUser().getId());
        return empOpt.map(e -> !"SUSPENDED".equalsIgnoreCase(e.getStatus())
                && !"DEACTIVATED".equalsIgnoreCase(e.getStatus())).orElse(true);
    }

    private ProfileSharePreferencesDTO getOrCreatePreferencesDto(AccessContext ctx) {
        Optional<ProfileSharePreference> opt = preferenceRepository.findByOrganizationIdAndUserId(
                ctx.organization().getId(), ctx.user().getId());
        if (opt.isPresent()) {
            return toPreferencesDto(opt.get());
        }
        ProfileSharePreference created = preferenceRepository.save(ProfileSharePreference.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .user(ctx.user())
                .defaultDocFields(String.join(",", DEFAULT_DOC_FIELDS))
                .defaultCardFields(String.join(",", DEFAULT_CARD_FIELDS))
                .defaultDocTheme("EXECUTIVE_LIGHT")
                .defaultCardTheme("BRICK_LIME")
                .defaultPageFormat("A4")
                .defaultAllowDownload(true)
                .defaultProfileMode("SNAPSHOT")
                .build());
        return toPreferencesDto(created);
    }

    private ProfileSharePreferencesDTO toPreferencesDto(ProfileSharePreference p) {
        return ProfileSharePreferencesDTO.builder()
                .defaultDocFields(parseCommaList(p.getDefaultDocFields(), DEFAULT_DOC_FIELDS))
                .defaultCardFields(parseCommaList(p.getDefaultCardFields(), DEFAULT_CARD_FIELDS))
                .defaultDocTheme(p.getDefaultDocTheme())
                .defaultCardTheme(p.getDefaultCardTheme())
                .defaultPageFormat(p.getDefaultPageFormat())
                .defaultAllowDownload(Boolean.TRUE.equals(p.getDefaultAllowDownload()))
                .defaultProfileMode(p.getDefaultProfileMode())
                .build();
    }

    private static boolean isPersonalOrg(Organization org) {
        return org != null && "PERSONAL".equalsIgnoreCase(org.getAccountType());
    }

    private static boolean isInternalOwnerTitle(String title) {
        if (title == null) return false;
        String t = title.trim();
        return t.isEmpty() || t.equalsIgnoreCase("Owner") || t.equalsIgnoreCase("Organization Owner");
    }

    private List<SelectableFieldOption> buildDocFieldOptions(ProfileSnapshotData s, List<String> selected, boolean personal) {
        Set<String> sel = new HashSet<>(selected);
        List<SelectableFieldOption> opts = new ArrayList<>();
        opts.add(opt("IDENTITY", "Profile picture & Full name", "DOCUMENT", true, true, sel));
        if (!personal) {
            opts.add(opt("JOB_TITLE", "Designation / Job title", "DOCUMENT", true, isNonBlank(s.getJobTitle()), sel));
        } else if (isNonBlank(s.getJobTitle())) {
            opts.add(opt("JOB_TITLE", "Headline", "DOCUMENT", false, true, sel));
        }
        opts.add(opt("SUMMARY", "Professional introduction", "DOCUMENT", false, isNonBlank(s.getProfessionalSummary()), sel));
        opts.add(opt("ORGANIZATION", personal ? "Workspace name" : "Organization name", "DOCUMENT", false, isNonBlank(s.getOrganizationName()), sel));
        if (!personal) {
            opts.add(opt("DEPARTMENT", "Department", "DOCUMENT", false, isNonBlank(s.getDepartmentName()), sel));
        }
        opts.add(opt("EMAIL", personal ? "Email" : "Work email", "DOCUMENT", false, isNonBlank(s.getWorkEmail()), sel));
        opts.add(opt("PHONE", "Phone number", "DOCUMENT", false, isNonBlank(s.getPhoneNumber()), sel));
        opts.add(opt("LOCATION", "Location", "DOCUMENT", false, isNonBlank(s.getWorkLocation()), sel));
        if (!personal) {
            opts.add(opt("EMPLOYMENT", "Employment type & joining date", "DOCUMENT", false, isNonBlank(s.getEmploymentType()) || isNonBlank(s.getJoiningDate()), sel));
            opts.add(opt("HIERARCHY", "Access role & reporting manager", "DOCUMENT", false, isNonBlank(s.getAccessRoleName()) || isNonBlank(s.getReportingManagerName()), sel));
        }
        opts.add(opt("SKILLS", "Skills, expertise & certifications", "DOCUMENT", false, (s.getSkills() != null && !s.getSkills().isEmpty()) || (s.getCertifications() != null && !s.getCertifications().isEmpty()), sel));
        opts.add(opt("WORK_SUMMARY", "Work summary & delivery metrics", "DOCUMENT", false, s.getTotalProjects() != null || s.getCompletedTasks() != null, sel));
        opts.add(opt("ACHIEVEMENTS", "Completed milestones & achievements", "DOCUMENT", false, s.getAchievements() != null && !s.getAchievements().isEmpty(), sel));
        return opts;
    }

    private List<SelectableFieldOption> buildCardFieldOptions(ProfileSnapshotData s, List<String> selected, boolean personal) {
        Set<String> sel = new HashSet<>(selected);
        List<SelectableFieldOption> opts = new ArrayList<>();
        opts.add(opt("IDENTITY", "Full name", "CARD", true, true, sel));
        opts.add(opt("PROFILE_PHOTO", "Profile picture / initials", "CARD", false, true, sel));
        if (!personal) {
            opts.add(opt("JOB_TITLE", "Current role / Designation", "CARD", false, isNonBlank(s.getJobTitle()) || isNonBlank(s.getAccessRoleName()), sel));
        } else if (isNonBlank(s.getJobTitle())) {
            opts.add(opt("JOB_TITLE", "Headline", "CARD", false, true, sel));
        }
        opts.add(opt("ORGANIZATION", personal ? "Workspace name" : "Company / Organization name", "CARD", false, isNonBlank(s.getOrganizationName()), sel));
        if (!personal) {
            opts.add(opt("DEPARTMENT", "Department", "CARD", false, isNonBlank(s.getDepartmentName()), sel));
            opts.add(opt("EXPERIENCE", "Experience & tenure", "CARD", false, isNonBlank(s.getExperienceLabel()) || isNonBlank(s.getJoiningDate()), sel));
        }
        opts.add(opt("EMAIL", personal ? "Email" : "Work email", "CARD", false, isNonBlank(s.getWorkEmail()), sel));
        opts.add(opt("PHONE", "Phone number", "CARD", false, isNonBlank(s.getPhoneNumber()), sel));
        opts.add(opt("LOCATION", "Location", "CARD", false, isNonBlank(s.getWorkLocation()), sel));
        opts.add(opt("SKILLS", "Top skills", "CARD", false, s.getSkills() != null && !s.getSkills().isEmpty(), sel));
        opts.add(opt("SUMMARY", "Short professional summary", "CARD", false, isNonBlank(s.getProfessionalSummary()), sel));
        opts.add(opt("WEBSITE", "Website / LinkedIn", "CARD", false, isNonBlank(s.getWebsiteOrLinkedIn()), sel));
        opts.add(opt("QR_CODE", "QR code to digital profile", "CARD", false, true, sel));
        return opts;
    }

    private SelectableFieldOption opt(String key, String label, String grp, boolean mandatory, boolean avail, Set<String> sel) {
        return SelectableFieldOption.builder()
                .key(key)
                .label(label)
                .group(grp)
                .mandatory(mandatory)
                .available(avail)
                .defaultSelected(mandatory || sel.contains(key))
                .build();
    }

    private List<String> normalizeDocFields(List<String> input) {
        Set<String> out = new LinkedHashSet<>();
        out.add("IDENTITY");
        out.add("JOB_TITLE");
        List<String> src = (input != null && !input.isEmpty()) ? input : DEFAULT_DOC_FIELDS;
        for (String raw : src) {
            if (raw == null) continue;
            String k = raw.trim().toUpperCase(Locale.ROOT);
            if (ALL_DOC_FIELD_KEYS.contains(k)) out.add(k);
        }
        return List.copyOf(out);
    }

    private List<String> normalizeCardFields(List<String> input) {
        Set<String> out = new LinkedHashSet<>();
        out.add("IDENTITY");
        List<String> src = (input != null && !input.isEmpty()) ? input : DEFAULT_CARD_FIELDS;
        for (String raw : src) {
            if (raw == null) continue;
            String k = raw.trim().toUpperCase(Locale.ROOT);
            if (ALL_CARD_FIELD_KEYS.contains(k)) out.add(k);
        }
        return List.copyOf(out);
    }

    private List<String> normalizeRecipientEmails(List<String> raw) {
        if (raw == null) return List.of();
        return raw.stream()
                .filter(Objects::nonNull)
                .map(s -> s.trim().toLowerCase(Locale.ROOT))
                .filter(s -> s.contains("@") && s.contains("."))
                .distinct()
                .toList();
    }

    private Instant resolveExpiry(String preset, Instant customExpiryAt) {
        Instant now = Instant.now();
        if (customExpiryAt != null) {
            if (customExpiryAt.isBefore(now)) {
                throw new BadRequestException("Custom link expiry must be in the future.");
            }
            return customExpiryAt;
        }
        String p = preset != null ? preset.trim().toUpperCase(Locale.ROOT) : "7_DAYS";
        return switch (p) {
            case "1_DAY" -> now.plus(1, ChronoUnit.DAYS);
            case "30_DAYS" -> now.plus(30, ChronoUnit.DAYS);
            default -> now.plus(7, ChronoUnit.DAYS);
        };
    }

    private String computeEffectiveStatus(ProfileShareLink link, Instant now) {
        if ("REVOKED".equalsIgnoreCase(link.getStatus())) return "REVOKED";
        if (link.getExpiryAt() != null && link.getExpiryAt().isBefore(now)) return "EXPIRED";
        return "ACTIVE";
    }

    private void recordHistory(
            AccessContext ctx,
            ProfileShareLink link,
            ProfileShareDocument doc,
            ProfileShareCard card,
            String itemType,
            String method,
            String recipientSummary,
            Instant expiryAt,
            String details) {
        historyRepository.save(ProfileShareHistory.builder()
                .id(UUID.randomUUID())
                .organization(ctx.organization())
                .user(ctx.user())
                .shareLink(link)
                .document(doc)
                .card(card)
                .sharedItemType(itemType)
                .shareMethod(method)
                .recipientSummary(recipientSummary)
                .expiryAt(expiryAt)
                .status(link != null ? link.getStatus() : "COMPLETED")
                .details(details)
                .build());
    }

    private GeneratedDocumentResponseDTO toDocResponse(ProfileShareDocument d) {
        return GeneratedDocumentResponseDTO.builder()
                .id(d.getId())
                .documentTitle(d.getDocumentTitle())
                .theme(d.getTheme())
                .pageFormat(d.getPageFormat())
                .fileSizeBytes(d.getFileSizeBytes() != null ? d.getFileSizeBytes() : 0L)
                .selectedFields(parseCommaList(d.getSelectedFields(), DEFAULT_DOC_FIELDS))
                .downloadUrl("/api/profile/me/share-documents/" + d.getId() + "/download")
                .generatedAt(d.getGeneratedAt())
                .build();
    }

    private GeneratedCardResponseDTO toCardResponse(ProfileShareCard c, String qrTargetUrl) {
        return GeneratedCardResponseDTO.builder()
                .id(c.getId())
                .designTemplate(c.getDesignTemplate())
                .selectedFields(parseCommaList(c.getSelectedFields(), DEFAULT_CARD_FIELDS))
                .pngDownloadUrl("/api/profile/me/share-cards/" + c.getId() + "/download?format=png")
                .pdfDownloadUrl("/api/profile/me/share-cards/" + c.getId() + "/download?format=pdf")
                .qrSvg(qrTargetUrl != null ? QrCodeGenerator.renderSvg(qrTargetUrl, 132) : null)
                .qrTargetUrl(qrTargetUrl)
                .generatedAt(c.getGeneratedAt())
                .build();
    }

    private ProfileShareLinkDTO toLinkDto(ProfileShareLink l, String shareUrl, List<String> recipients) {
        return ProfileShareLinkDTO.builder()
                .id(l.getId())
                .shareTokenPreview(l.getShareTokenPreview())
                .shareUrl(shareUrl)
                .qrSvg(shareUrl != null ? QrCodeGenerator.renderSvg(shareUrl, 132) : null)
                .documentId(l.getDocument() != null ? l.getDocument().getId() : null)
                .cardId(l.getCard() != null ? l.getCard().getId() : null)
                .accessType(l.getAccessType())
                .expiryAt(l.getExpiryAt())
                .passwordProtected(l.getPasswordHash() != null && !l.getPasswordHash().isBlank())
                .allowDownload(Boolean.TRUE.equals(l.getAllowDownload()))
                .profileMode(l.getProfileMode())
                .documentFields(parseCommaList(l.getSelectedDocFields(), DEFAULT_DOC_FIELDS))
                .cardFields(parseCommaList(l.getSelectedCardFields(), DEFAULT_CARD_FIELDS))
                .recipientEmails(recipients)
                .openCount(l.getOpenCount() != null ? l.getOpenCount() : 0)
                .downloadCount(l.getDownloadCount() != null ? l.getDownloadCount() : 0)
                .firstOpenedAt(l.getFirstOpenedAt())
                .lastOpenedAt(l.getLastOpenedAt())
                .status(l.getStatus())
                .createdAt(l.getCreatedAt())
                .revokedAt(l.getRevokedAt())
                .build();
    }

    private String buildRelativeStorageKey(UUID orgId, UUID userId, String filename) {
        return orgId + "/" + userId + "/" + filename;
    }

    private void writePrivateAsset(String relativeKey, byte[] content) {
        Path root = Path.of(storageBaseDir).toAbsolutePath().normalize();
        Path target = root.resolve(relativeKey).normalize();
        if (!target.startsWith(root)) {
            throw new BadRequestException("Invalid asset storage path.");
        }
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to write generated share asset", ex);
        }
    }

    private byte[] readPrivateAsset(String relativeKey) {
        Path root = Path.of(storageBaseDir).toAbsolutePath().normalize();
        Path target = root.resolve(relativeKey).normalize();
        if (!target.startsWith(root) || !Files.exists(target)) {
            throw new ResourceNotFoundException("Generated share file not found.");
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read generated share file", ex);
        }
    }

    private String generateSecureToken() {
        byte[] buf = new byte[24];
        SECURE_RANDOM.nextBytes(buf);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private String serializeJson(Object obj) {
        try {
            return JSON.writeValueAsString(obj);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize profile snapshot", ex);
        }
    }

    private List<String> parseCommaList(String raw, List<String> fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private String sanitizeFilename(String raw) {
        String s = raw == null ? "brick-profile" : raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        s = s.replaceAll("^-+|-+$", "");
        return s.isEmpty() ? "brick-profile" : s;
    }

    private String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) return "";
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    private boolean isNonBlank(String s) {
        return s != null && !s.isBlank();
    }

    private String firstNonBlank(String... vals) {
        for (String v : vals) {
            if (isNonBlank(v)) return v.trim();
        }
        return null;
    }
}
