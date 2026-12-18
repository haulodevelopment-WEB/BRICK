package com.brick.common.service;

import com.brick.common.exception.BadRequestException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Shared image upload storage under uploads/{scope}/ served via WebMvcConfig.
 * Verifies magic bytes and derives extensions from verified raster image types.
 */
@Service
@Slf4j
public class ImageStorageService {

    private static final long MAX_FILE_SIZE_BYTES = 5L * 1024L * 1024L;
    private static final Set<String> ALLOWED_SCOPES = Set.of("departments", "teams", "daily-updates", "avatars");

    public Map<String, String> storeImage(MultipartFile file, String scope) {
        return storeImage(file, scope, MAX_FILE_SIZE_BYTES);
    }

    public Map<String, String> storeImage(MultipartFile file, String scope, long maxSizeBytes) {
        String normalizedScope = scope == null ? "departments" : scope.trim().toLowerCase();
        if (!ALLOWED_SCOPES.contains(normalizedScope)) {
            throw new BadRequestException("Unsupported upload scope: " + scope);
        }
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Uploaded image cannot be empty");
        }
        if (file.getSize() > maxSizeBytes) {
            throw new BadRequestException("Image file size exceeds " + (maxSizeBytes / (1024 * 1024)) + "MB limit");
        }

        byte[] bytes;
        try (InputStream in = file.getInputStream()) {
            bytes = in.readAllBytes();
        } catch (IOException ex) {
            log.error("Failed reading uploaded image stream", ex);
            throw new IllegalStateException("Could not read uploaded image", ex);
        }

        String verifiedExt = detectVerifiedImageExtension(bytes, file.getContentType());
        if (verifiedExt == null) {
            throw new BadRequestException("Only valid PNG, JPEG, WebP, or GIF raster images are supported");
        }

        try {
            Path uploadDir = Paths.get("uploads", normalizedScope).toAbsolutePath().normalize();
            if (!Files.exists(uploadDir)) {
                Files.createDirectories(uploadDir);
            }
            String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "image" + verifiedExt;
            String baseName = extractSafeBaseName(originalName);
            String storedFileName = UUID.randomUUID() + "_" + baseName + verifiedExt;
            Path targetPath = uploadDir.resolve(storedFileName).normalize();
            if (!targetPath.startsWith(uploadDir)) {
                throw new BadRequestException("Invalid upload path");
            }
            Files.write(targetPath, bytes);

            return Map.of(
                    "url", "/uploads/" + normalizedScope + "/" + storedFileName,
                    "fileName", baseName + verifiedExt
            );
        } catch (IOException ex) {
            log.error("Failed to store uploaded image under scope {}", normalizedScope, ex);
            throw new IllegalStateException("Could not store uploaded image", ex);
        }
    }

    public void deleteImageByUrl(String publicUrl, String expectedScope) {
        if (publicUrl == null || publicUrl.isBlank() || expectedScope == null) {
            return;
        }
        String normalizedScope = expectedScope.trim().toLowerCase();
        String prefix = "/uploads/" + normalizedScope + "/";
        if (!publicUrl.startsWith(prefix)) {
            return;
        }
        String fileName = publicUrl.substring(prefix.length());
        if (fileName.isBlank() || fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
            return;
        }
        try {
            Path uploadDir = Paths.get("uploads", normalizedScope).toAbsolutePath().normalize();
            Path targetPath = uploadDir.resolve(fileName).normalize();
            if (targetPath.startsWith(uploadDir) && Files.isRegularFile(targetPath)) {
                Files.deleteIfExists(targetPath);
            }
        } catch (IOException ex) {
            log.warn("Could not delete old image file {}: {}", publicUrl, ex.getMessage());
        }
    }

    private String detectVerifiedImageExtension(byte[] bytes, String declaredContentType) {
        if (bytes == null || bytes.length < 4) {
            return null;
        }
        if (declaredContentType != null && declaredContentType.toLowerCase().contains("svg")) {
            return null;
        }
        // PNG: 89 50 4E 47
        if ((bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47) {
            return ".png";
        }
        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return ".jpg";
        }
        // GIF: GIF8
        if (bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == '8') {
            return ".gif";
        }
        // WEBP: RIFF....WEBP
        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return ".webp";
        }
        return null;
    }

    private String extractSafeBaseName(String originalName) {
        String fileOnly = originalName.replace('\\', '/');
        int slashIdx = fileOnly.lastIndexOf('/');
        if (slashIdx >= 0) {
            fileOnly = fileOnly.substring(slashIdx + 1);
        }
        int dotIdx = fileOnly.lastIndexOf('.');
        if (dotIdx > 0) {
            fileOnly = fileOnly.substring(0, dotIdx);
        }
        String sanitized = fileOnly.replaceAll("[^a-zA-Z0-9._-]", "_");
        return sanitized.isBlank() ? "image" : sanitized.substring(0, Math.min(60, sanitized.length()));
    }
}
