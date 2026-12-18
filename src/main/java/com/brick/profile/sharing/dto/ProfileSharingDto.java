package com.brick.profile.sharing.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ProfileSharingDto {

    private ProfileSharingDto() {
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileSnapshotData {
        private String fullName;
        private String initials;
        private String avatarUrl;
        private String jobTitle;
        private String departmentName;
        private String organizationName;
        private String accountStatus;
        private String professionalSummary;
        private String workEmail;
        private String phoneNumber;
        private String workLocation;
        private String timezone;
        private String employmentType;
        private String joiningDate;
        private String experienceLabel;
        private String accessRoleName;
        private String teamResponsibility;
        private String reportingManagerName;
        private String websiteOrLinkedIn;
        private List<String> skills;
        private List<String> certifications;
        private List<String> achievements;
        private Integer totalProjects;
        private Integer completedProjects;
        private Integer completedTasks;
        private Integer onTimeDeliveryPercent;
        private String avgTaskCompletionTime;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SelectableFieldOption {
        private String key;
        private String label;
        private String group; // DOCUMENT, CARD
        private boolean mandatory;
        private boolean available;
        private boolean defaultSelected;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileSharePreviewDTO {
        private boolean canShareOwnProfile;
        private boolean canShareExternal;
        private ProfileSnapshotData sourceProfile;
        private ProfileSnapshotData documentPreview;
        private ProfileSnapshotData cardPreview;
        private List<String> selectedDocumentFields;
        private List<String> selectedCardFields;
        private List<SelectableFieldOption> documentFieldOptions;
        private List<SelectableFieldOption> cardFieldOptions;
        private ProfileSharePreferencesDTO preferences;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileDocumentRequestDTO {
        private String documentTitle;
        private String theme; // EXECUTIVE_LIGHT, SLATE_DARK, BRICK_LIME
        private String pageFormat; // A4, LETTER
        private List<String> selectedFields;
        private Boolean includeOrgBranding;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GeneratedDocumentResponseDTO {
        private UUID id;
        private String documentTitle;
        private String theme;
        private String pageFormat;
        private long fileSizeBytes;
        private List<String> selectedFields;
        private String downloadUrl;
        private Instant generatedAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileCardRequestDTO {
        private String designTemplate; // BRICK_LIME, MIDNIGHT_SLATE, CLASSIC_LIGHT, MINIMAL_STONE
        private List<String> selectedFields;
        private String qrTargetUrl;
        private Boolean includeBrickBranding;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GeneratedCardResponseDTO {
        private UUID id;
        private String designTemplate;
        private List<String> selectedFields;
        private String pngDownloadUrl;
        private String pdfDownloadUrl;
        private String qrSvg;
        private String qrTargetUrl;
        private Instant generatedAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateShareLinkRequestDTO {
        private Boolean includeDocument;
        private Boolean includeCard;
        private UUID existingDocumentId;
        private UUID existingCardId;
        private String documentTitle;
        private String documentTheme;
        private String pageFormat;
        private String cardTemplate;
        private List<String> documentFields;
        private List<String> cardFields;
        private String accessType; // ANYONE_WITH_LINK, SPECIFIC_RECIPIENTS
        private List<String> recipientEmails;
        private String expiryPreset; // 1_DAY, 7_DAYS, 30_DAYS, CUSTOM
        private Instant customExpiryAt;
        private String password;
        private Boolean allowDownload;
        private String profileMode; // SNAPSHOT, LIVE
        private String customHeadline;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileShareLinkDTO {
        private UUID id;
        private String shareTokenPreview;
        private String shareUrl;
        private String qrSvg;
        private UUID documentId;
        private UUID cardId;
        private String accessType;
        private Instant expiryAt;
        private boolean passwordProtected;
        private boolean allowDownload;
        private String profileMode;
        private List<String> documentFields;
        private List<String> cardFields;
        private List<String> recipientEmails;
        private int openCount;
        private int downloadCount;
        private Instant firstOpenedAt;
        private Instant lastOpenedAt;
        private String status;
        private Instant createdAt;
        private Instant revokedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileShareBundleResponseDTO {
        private GeneratedDocumentResponseDTO document;
        private GeneratedCardResponseDTO card;
        private ProfileShareLinkDTO shareLink;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileShareHistoryDTO {
        private UUID id;
        private UUID shareLinkId;
        private UUID documentId;
        private UUID cardId;
        private String sharedItemType;
        private String shareMethod;
        private String recipientSummary;
        private Instant expiryAt;
        private String status;
        private String details;
        private Instant createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileShareEmailRequestDTO {
        private String recipientEmail;
        private String recipientName;
        private String message;
        private Boolean includeDocument;
        private Boolean includeCard;
        private List<String> documentFields;
        private List<String> cardFields;
        private String documentTheme;
        private String cardTemplate;
        private Boolean allowDownload;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileShareEmailResponseDTO {
        private boolean sent;
        private String deliveryStatus;
        private String recipientEmail;
        private String shareUrl;
        private String subject;
        private Instant sentAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProfileSharePreferencesDTO {
        private List<String> defaultDocFields;
        private List<String> defaultCardFields;
        private String defaultDocTheme;
        private String defaultCardTheme;
        private String defaultPageFormat;
        private boolean defaultAllowDownload;
        private String defaultProfileMode;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PublicSharedProfileDTO {
        private String status; // ACTIVE, PASSWORD_REQUIRED, RECIPIENT_REQUIRED, EXPIRED, REVOKED, UNAVAILABLE
        private boolean passwordRequired;
        private boolean recipientVerificationRequired;
        private boolean allowDownload;
        private String profileMode;
        private Instant generatedAt;
        private Instant expiryAt;
        private boolean hasDocument;
        private boolean hasCard;
        private String cardTemplate;
        private String documentTheme;
        private ProfileSnapshotData documentProfile;
        private ProfileSnapshotData cardProfile;
        private String documentDownloadUrl;
        private String cardPngDownloadUrl;
        private String cardPdfDownloadUrl;
        private String qrSvg;
        private String shareUrl;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VerifyShareAccessRequestDTO {
        private String password;
        private String recipientEmail;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ExtendLinkExpiryRequestDTO {
        private Integer extendDays;
        private Instant customExpiryAt;
    }
}
