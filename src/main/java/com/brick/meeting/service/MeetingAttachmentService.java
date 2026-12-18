package com.brick.meeting.service;

import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.meeting.dto.MeetingAttachmentDto;
import com.brick.meeting.entity.Meeting;
import com.brick.meeting.entity.MeetingAttachment;
import com.brick.meeting.entity.MeetingComment;
import com.brick.meeting.enums.MeetingAttachmentVisibility;
import com.brick.meeting.enums.MeetingCommentType;
import com.brick.meeting.repository.MeetingAttachmentRepository;
import com.brick.meeting.repository.MeetingCommentRecipientRepository;
import com.brick.meeting.repository.MeetingCommentRepository;
import com.brick.organization.entity.Organization;
import com.brick.security.OrganizationAccessService;
import com.brick.security.OrganizationAccessService.AccessContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class MeetingAttachmentService {

    public static final long MAX_FILE_SIZE_BYTES = 10L * 1024L * 1024L;
    private static final Set<String> BLOCKED_EXTENSIONS = Set.of(
            "exe", "bat", "cmd", "sh", "ps1", "msi", "dll", "com", "scr",
            "vbs", "js", "jse", "jar", "html", "htm", "svg", "xhtml"
    );

    private static final Path STORAGE_ROOT = Paths.get("storage", "meeting-attachments").toAbsolutePath().normalize();

    private final OrganizationAccessService accessService;
    private final MeetingPermissionService permissionService;
    private final MeetingMapperHelper mapper;
    private final MeetingService meetingService;
    private final MeetingAttachmentRepository attachmentRepository;
    private final MeetingCommentRepository commentRepository;
    private final MeetingCommentRecipientRepository recipientRepository;

    public record DownloadableAttachment(MeetingAttachment metadata, Resource resource) {}

    @Transactional
    public MeetingAttachmentDto uploadAttachment(UUID meetingId, UUID commentId, MultipartFile file) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Organization org = ctx.organization();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, org.getId());
        permissionService.requireCanViewMeeting(ctx, meeting);

        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Select a non-empty file to upload.");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BadRequestException("Attachment exceeds maximum allowed size of 10 MB.");
        }

        String originalName = sanitizeFilename(file.getOriginalFilename());
        String ext = extractExtension(originalName);
        if (BLOCKED_EXTENSIONS.contains(ext)) {
            throw new BadRequestException("File extension ." + ext + " is blocked for security.");
        }

        MeetingAttachmentVisibility visibility = MeetingAttachmentVisibility.PUBLIC;
        if (commentId != null) {
            MeetingComment comment = commentRepository
                    .findByIdAndMeetingIdAndOrganizationId(commentId, meeting.getId(), org.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Comment not found: " + commentId));
            boolean isRec = recipientRepository.existsByCommentIdAndRecipientId(comment.getId(), ctx.user().getId());
            if (!permissionService.canViewComment(ctx.user().getId(), meeting, comment, isRec)) {
                throw new ForbiddenException("You do not have permission to attach files to this comment.");
            }
            if (comment.getCommentType() == MeetingCommentType.PRIVATE) {
                visibility = MeetingAttachmentVisibility.PRIVATE;
            }
        } else if (!permissionService.canEditMeeting(ctx, meeting)
                && !permissionService.isActiveParticipant(meeting.getId(), ctx.user().getId())) {
            throw new ForbiddenException("Only meeting participants can upload meeting attachments.");
        }

        String safeStoredName = UUID.randomUUID() + (ext.isEmpty() ? "" : "." + ext);
        Path targetDir = STORAGE_ROOT.resolve(org.getId().toString()).resolve(meeting.getId().toString()).normalize();
        Path targetFile = targetDir.resolve(safeStoredName).normalize();
        if (!targetFile.startsWith(STORAGE_ROOT)) {
            throw new BadRequestException("Invalid storage path.");
        }

        try {
            Files.createDirectories(targetDir);
            Files.copy(file.getInputStream(), targetFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new BadRequestException("Failed to store meeting attachment: " + e.getMessage());
        }

        String contentType = (file.getContentType() != null && !file.getContentType().isBlank())
                ? file.getContentType()
                : "application/octet-stream";

        MeetingAttachment saved = attachmentRepository.save(MeetingAttachment.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .meeting(meeting)
                .uploadedBy(ctx.user())
                .commentId(commentId)
                .visibility(visibility)
                .originalFileName(originalName)
                .storedPath(targetFile.toString())
                .contentType(contentType)
                .fileSize(file.getSize())
                .build());

        if (visibility == MeetingAttachmentVisibility.PUBLIC) {
            meetingService.recordActivity(org, meeting, ctx.user(), "ATTACHMENT_ADDED",
                    ctx.user().getFullName() + " attached \"" + originalName + "\".");
        }
        return mapper.toAttachmentDto(saved);
    }

    @Transactional(readOnly = true)
    public List<MeetingAttachmentDto> listVisibleAttachments(UUID meetingId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, ctx.organization().getId());
        permissionService.requireCanViewMeeting(ctx, meeting);
        return attachmentRepository.findByMeetingIdOrderByCreatedAtDesc(meeting.getId()).stream()
                .filter(att -> permissionService.canViewAttachment(ctx, meeting, att))
                .map(mapper::toAttachmentDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public DownloadableAttachment loadAttachmentForDownload(UUID meetingId, UUID attachmentId) {
        AccessContext ctx = accessService.requireAuthenticatedContext();
        Meeting meeting = permissionService.requireOrgMeeting(meetingId, ctx.organization().getId());
        MeetingAttachment att = attachmentRepository.findByIdAndOrganizationId(attachmentId, ctx.organization().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Attachment not found: " + attachmentId));

        if (!permissionService.canViewAttachment(ctx, meeting, att)) {
            throw new ForbiddenException("You do not have permission to access this attachment.");
        }
        try {
            Path path = Paths.get(att.getStoredPath()).toAbsolutePath().normalize();
            if (!Files.exists(path)) {
                throw new ResourceNotFoundException("Attachment file missing on disk.");
            }
            return new DownloadableAttachment(att, new UrlResource(path.toUri()));
        } catch (ResourceNotFoundException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("Unable to read attachment file.");
        }
    }

    private String sanitizeFilename(String raw) {
        String base = (raw == null || raw.isBlank()) ? "attachment" : raw.trim();
        base = base.replaceAll("[\\\\/]+", "_").replaceAll("[^a-zA-Z0-9._ -]", "_");
        if (base.length() > 200) {
            base = base.substring(base.length() - 200);
        }
        return base.isBlank() ? "attachment" : base;
    }

    private String extractExtension(String filename) {
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) {
            return "";
        }
        return filename.substring(idx + 1).toLowerCase(Locale.ROOT);
    }
}
