package com.brick.inbox.service;

import com.brick.common.exception.BadRequestException;
import com.brick.common.exception.ForbiddenException;
import com.brick.common.exception.ResourceNotFoundException;
import com.brick.inbox.dto.PersonalAttachmentDto;
import com.brick.inbox.entity.PersonalConversation;
import com.brick.inbox.entity.PersonalMessage;
import com.brick.inbox.entity.PersonalMessageAttachment;
import com.brick.inbox.repository.PersonalConversationMemberRepository;
import com.brick.inbox.repository.PersonalMessageAttachmentRepository;
import com.brick.inbox.repository.PersonalMessageRepository;
import com.brick.security.OrganizationAccessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class PersonalAttachmentService {

    private static final long MAX_FILE_SIZE_BYTES = 10L * 1024L * 1024L;
    private static final Path STORAGE_ROOT = Paths.get("storage", "personal-attachments").toAbsolutePath().normalize();
    private static final Path LEGACY_UPLOADS_ROOT = Paths.get("uploads", "personal").toAbsolutePath().normalize();

    private static final Set<String> BLOCKED_EXTENSIONS = Set.of(
            "exe", "bat", "cmd", "sh", "ps1", "msi", "dll", "com", "vbs", "js", "mjs",
            "jar", "html", "htm", "xhtml", "svg", "xml"
    );

    private static final Set<String> SAFE_INLINE_CONTENT_TYPES = Set.of(
            "application/pdf", "text/plain", "text/csv", "application/json",
            "image/png", "image/jpeg", "image/webp", "image/gif",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    );

    private final OrganizationAccessService accessService;
    private final PersonalConversationMemberRepository memberRepository;
    private final PersonalMessageRepository messageRepository;
    private final PersonalMessageAttachmentRepository attachmentRepository;
    private final InboxSseService sseService;

    public record DownloadableAttachment(PersonalMessageAttachment metadata, Resource resource) {}

    private record ValidatedUpload(MultipartFile file, String originalName, String cleanName, String contentType) {}

    @Transactional
    public List<PersonalAttachmentDto> uploadAttachments(UUID conversationId, UUID messageId, List<MultipartFile> files) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        var membership = memberRepository.findActiveMembership(orgId, conversationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Personal conversation not found: " + conversationId));
        PersonalConversation conversation = membership.getConversation();

        if (files == null || files.isEmpty()) {
            throw new BadRequestException("At least one attachment file is required");
        }

        PersonalMessage targetMessage = resolveTargetMessage(orgId, conversationId, messageId, userId);

        // Validate entire batch before writing any files to disk
        List<ValidatedUpload> validated = new ArrayList<>();
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                continue;
            }
            if (file.getSize() > MAX_FILE_SIZE_BYTES) {
                throw new BadRequestException("Attachment '" + sanitizeFileName(file.getOriginalFilename()) + "' exceeds 10MB limit");
            }
            String originalName = sanitizeFileName(file.getOriginalFilename());
            String ext = extractExtension(originalName);
            if (!ext.isEmpty() && BLOCKED_EXTENSIONS.contains(ext)) {
                throw new BadRequestException("File extension '." + ext + "' is blocked for security reasons");
            }
            String rawCt = file.getContentType() != null ? file.getContentType().trim().toLowerCase(Locale.ROOT) : "";
            String safeCt = SAFE_INLINE_CONTENT_TYPES.contains(rawCt) ? rawCt : "application/octet-stream";
            String cleanName = originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
            validated.add(new ValidatedUpload(file, originalName, cleanName, safeCt));
        }

        if (validated.isEmpty()) {
            throw new BadRequestException("Uploaded attachment files were empty");
        }

        Path orgUploadDir = STORAGE_ROOT.resolve(orgId.toString()).normalize();
        if (!orgUploadDir.startsWith(STORAGE_ROOT)) {
            throw new BadRequestException("Invalid organization attachment storage path");
        }
        try {
            if (!Files.exists(orgUploadDir)) {
                Files.createDirectories(orgUploadDir);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize personal attachment storage", ex);
        }

        List<Path> writtenPaths = new ArrayList<>();
        List<PersonalAttachmentDto> savedDtos = new ArrayList<>();
        try {
            for (ValidatedUpload item : validated) {
                UUID attachmentId = UUID.randomUUID();
                String storedFileName = attachmentId + "_" + item.cleanName();
                Path targetPath = orgUploadDir.resolve(storedFileName).normalize();
                if (!targetPath.startsWith(orgUploadDir)) {
                    throw new BadRequestException("Invalid attachment path");
                }

                try (InputStream in = item.file().getInputStream()) {
                    Files.copy(in, targetPath, StandardCopyOption.REPLACE_EXISTING);
                    writtenPaths.add(targetPath);
                } catch (IOException ex) {
                    log.error("Failed to store attachment {} for conversation {}", item.originalName(), conversationId, ex);
                    throw new IllegalStateException("Could not store uploaded attachment", ex);
                }

                PersonalMessageAttachment entity = PersonalMessageAttachment.builder()
                        .id(attachmentId)
                        .organization(ctx.organization())
                        .conversation(conversation)
                        .message(targetMessage)
                        .uploadedByUser(ctx.user())
                        .fileName(truncate(item.originalName(), 255))
                        .contentType(truncate(item.contentType(), 150))
                        .fileSize(item.file().getSize())
                        .storagePath(orgId + "/" + storedFileName)
                        .downloadUrl("/api/inbox/personal/attachments/" + attachmentId + "/download")
                        .build();
                entity = attachmentRepository.save(entity);
                savedDtos.add(toDto(entity));
            }
        } catch (RuntimeException ex) {
            for (Path p : writtenPaths) {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException cleanupEx) {
                    log.warn("Failed cleaning up attachment {} after rollback: {}", p, cleanupEx.getMessage());
                }
            }
            throw ex;
        }

        List<UUID> recipientUserIds = memberRepository.findByConversationWithUsers(orgId, conversationId).stream()
                .filter(m -> m.getDeletedAt() == null)
                .map(m -> m.getUser().getId())
                .toList();
        for (UUID uid : recipientUserIds) {
            sseService.notifyUser(orgId, uid, "personal-message-received",
                    Map.of("conversationId", conversationId.toString(), "action", "attachment"));
        }
        return savedDtos;
    }

    @Transactional(readOnly = true)
    public DownloadableAttachment loadAttachmentForDownload(UUID attachmentId) {
        OrganizationAccessService.AccessContext ctx = accessService.requireAuthenticatedContext();
        UUID orgId = ctx.organization().getId();
        UUID userId = ctx.user().getId();

        PersonalMessageAttachment att = attachmentRepository.findByIdAndOrganizationId(attachmentId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment not found: " + attachmentId));

        if (memberRepository.findActiveMembership(orgId, att.getConversation().getId(), userId).isEmpty()) {
            throw new ForbiddenException("You are not a participant of this conversation");
        }

        Path filePath = STORAGE_ROOT.resolve(att.getStoragePath()).normalize();
        if (!filePath.startsWith(STORAGE_ROOT) || !Files.exists(filePath)) {
            Path legacyPath = LEGACY_UPLOADS_ROOT.resolve(att.getStoragePath()).normalize();
            if (legacyPath.startsWith(LEGACY_UPLOADS_ROOT) && Files.exists(legacyPath)) {
                filePath = legacyPath;
            } else {
                throw new ResourceNotFoundException("Attachment file missing on storage");
            }
        }
        return new DownloadableAttachment(att, new FileSystemResource(filePath));
    }

    public PersonalAttachmentDto toDto(PersonalMessageAttachment att) {
        return PersonalAttachmentDto.builder()
                .id(att.getId())
                .conversationId(att.getConversation() != null ? att.getConversation().getId() : null)
                .messageId(att.getMessage() != null ? att.getMessage().getId() : null)
                .fileName(att.getFileName())
                .contentType(att.getContentType())
                .fileSize(att.getFileSize())
                .downloadUrl(att.getDownloadUrl())
                .uploadedByName(att.getUploadedByUser() != null ? att.getUploadedByUser().getFullName() : "Workspace Member")
                .createdAt(att.getCreatedAt())
                .build();
    }

    private PersonalMessage resolveTargetMessage(UUID orgId, UUID conversationId, UUID messageId, UUID userId) {
        if (messageId != null) {
            PersonalMessage target = messageRepository.findByIdAndOrganizationIdAndConversationId(messageId, orgId, conversationId)
                    .orElseThrow(() -> new ResourceNotFoundException("Message not found in conversation"));
            if (!target.getSenderUser().getId().equals(userId)) {
                throw new ForbiddenException("You can only attach files to your own messages");
            }
            return target;
        }
        List<PersonalMessage> messages = messageRepository.findByConversationOrderByCreatedAtAsc(orgId, conversationId);
        if (messages.isEmpty()) {
            throw new BadRequestException("Conversation has no messages to attach files to");
        }
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).getSenderUser().getId().equals(userId)) {
                return messages.get(i);
            }
        }
        throw new ForbiddenException("Send a message first before attaching files to this conversation");
    }

    private String sanitizeFileName(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return "attachment.bin";
        }
        String normalized = rawName.replace('\\', '/');
        int idx = normalized.lastIndexOf('/');
        String fileOnly = idx >= 0 ? normalized.substring(idx + 1) : normalized;
        fileOnly = fileOnly.replaceAll("[\\x00-\\x1f:*?\"<>|]", "_").trim();
        return fileOnly.isEmpty() ? "attachment.bin" : fileOnly;
    }

    private String extractExtension(String filename) {
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) return "";
        return filename.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }
}
