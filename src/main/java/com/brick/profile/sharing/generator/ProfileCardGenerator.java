package com.brick.profile.sharing.generator;

import com.brick.profile.sharing.dto.ProfileSharingDto.ProfileSnapshotData;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates high-resolution PNG Digital Profile Cards for easy sharing across external channels.
 * Deliberately excludes internal organizational access-level tiers by default.
 */
public final class ProfileCardGenerator {

    private ProfileCardGenerator() {
    }

    public static byte[] generateCardPng(
            ProfileSnapshotData card,
            String template,
            String qrTargetUrl,
            boolean includeBranding) {

        int w = 1080;
        int h = 620;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();

        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);

            boolean dark = "MIDNIGHT_SLATE".equalsIgnoreCase(template);
            boolean lime = "BRICK_LIME".equalsIgnoreCase(template);
            boolean stone = "MINIMAL_STONE".equalsIgnoreCase(template);

            Color bg = dark ? new Color(20, 26, 40)
                    : (lime ? new Color(221, 242, 71)
                    : (stone ? new Color(250, 247, 240) : Color.WHITE));
            Color border = dark ? new Color(46, 56, 78) : new Color(224, 221, 214);
            Color fg = dark ? Color.WHITE : new Color(18, 24, 38);
            Color muted = dark ? new Color(175, 186, 204) : new Color(86, 94, 108);
            Color accentBg = dark ? new Color(221, 242, 71) : new Color(20, 26, 40);
            Color accentFg = dark ? new Color(20, 26, 40) : new Color(221, 242, 71);

            g.setColor(bg);
            g.fill(new RoundRectangle2D.Double(0, 0, w, h, 36, 36));
            g.setStroke(new BasicStroke(3f));
            g.setColor(border);
            g.draw(new RoundRectangle2D.Double(1.5, 1.5, w - 3.0, h - 3.0, 36, 36));

            if (includeBranding) {
                g.setFont(new Font("SansSerif", Font.BOLD, 30));
                g.setColor(dark ? new Color(221, 242, 71) : fg);
                g.drawString("brick.", 54, 68);

                g.setFont(new Font("SansSerif", Font.BOLD, 16));
                g.setColor(muted);
                g.drawString("Verified in BRICK", 156, 66);
            }

            // Profile picture (if available) or Initials Avatar circle
            BufferedImage avatarImg = loadLocalAvatar(card.getAvatarUrl());
            if (avatarImg != null) {
                Shape prevClip = g.getClip();
                g.setClip(new Ellipse2D.Double(54, 118, 104, 104));
                int aw = avatarImg.getWidth();
                int ah = avatarImg.getHeight();
                double scale = Math.max(104.0 / aw, 104.0 / ah);
                int dw = (int) Math.round(aw * scale);
                int dh = (int) Math.round(ah * scale);
                int dx = 54 + (104 - dw) / 2;
                int dy = 118 + (104 - dh) / 2;
                g.drawImage(avatarImg, dx, dy, dw, dh, null);
                g.setClip(prevClip);
                g.setColor(border);
                g.setStroke(new BasicStroke(2.5f));
                g.draw(new Ellipse2D.Double(54, 118, 104, 104));
            } else {
                g.setColor(accentBg);
                g.fillOval(54, 118, 104, 104);
                g.setColor(accentFg);
                g.setFont(new Font("SansSerif", Font.BOLD, 36));
                String initials = (card.getInitials() != null && !card.getInitials().isBlank()) ? card.getInitials() : "BR";
                FontMetrics fmInit = g.getFontMetrics();
                g.drawString(initials, 54 + (104 - fmInit.stringWidth(initials)) / 2, 118 + 65);
            }

            // Identity text
            g.setColor(fg);
            g.setFont(new Font("SansSerif", Font.BOLD, 40));
            g.drawString(safe(card.getFullName(), "BRICK Member"), 182, 160);

            String sub = joinNonBlank(card.getJobTitle(), joinNonBlank(card.getDepartmentName(), card.getOrganizationName()));
            g.setFont(new Font("SansSerif", Font.PLAIN, 22));
            g.setColor(muted);
            g.drawString(sub, 182, 198);

            // Divider
            g.setColor(border);
            g.fillRect(54, 256, w - 340, 2);

            // Contact & summary details on left
            int infoY = 304;
            if (isPresent(card.getExperienceLabel())) {
                g.setColor(fg);
                g.setFont(new Font("SansSerif", Font.BOLD, 19));
                g.drawString("Experience: " + card.getExperienceLabel(), 54, infoY);
                infoY += 34;
            }
            if (isPresent(card.getWorkEmail())) {
                g.setColor(fg);
                g.setFont(new Font("SansSerif", Font.BOLD, 20));
                g.drawString(card.getWorkEmail(), 54, infoY);
                infoY += 34;
            }
            if (isPresent(card.getPhoneNumber())) {
                g.setColor(muted);
                g.setFont(new Font("SansSerif", Font.PLAIN, 19));
                g.drawString(card.getPhoneNumber(), 54, infoY);
                infoY += 32;
            }
            if (isPresent(card.getWorkLocation())) {
                g.setColor(muted);
                g.setFont(new Font("SansSerif", Font.PLAIN, 18));
                g.drawString("Location: " + card.getWorkLocation(), 54, infoY);
                infoY += 32;
            }
            if (isPresent(card.getWebsiteOrLinkedIn())) {
                g.setColor(muted);
                g.setFont(new Font("SansSerif", Font.PLAIN, 18));
                g.drawString(card.getWebsiteOrLinkedIn(), 54, infoY);
                infoY += 32;
            }
            if (card.getSkills() != null && !card.getSkills().isEmpty() && infoY <= 495) {
                g.setColor(fg);
                g.setFont(new Font("SansSerif", Font.BOLD, 17));
                String skillsLine = "Skills: " + String.join(", ", card.getSkills().stream().limit(5).toList());
                for (String line : wrap(skillsLine, 54)) {
                    if (infoY > 520) break;
                    g.drawString(line, 54, infoY);
                    infoY += 26;
                }
            }
            if (isPresent(card.getProfessionalSummary())) {
                g.setColor(muted);
                g.setFont(new Font("SansSerif", Font.PLAIN, 18));
                for (String line : wrap(card.getProfessionalSummary(), 52)) {
                    if (infoY > 525) break;
                    g.drawString(line, 54, infoY);
                    infoY += 28;
                }
            }

            // QR block on right
            if (isPresent(qrTargetUrl)) {
                BufferedImage qrImg = QrCodeGenerator.renderImage(qrTargetUrl, 212, new Color(17, 24, 39), Color.WHITE);
                int qx = w - 270;
                int qy = 148;
                g.setColor(Color.WHITE);
                g.fill(new RoundRectangle2D.Double(qx - 14, qy - 14, 232, 232, 18, 18));
                g.setColor(border);
                g.draw(new RoundRectangle2D.Double(qx - 14, qy - 14, 232, 232, 18, 18));
                g.drawImage(qrImg, qx, qy, 204, 204, null);

                g.setColor(muted);
                g.setFont(new Font("SansSerif", Font.BOLD, 15));
                g.drawString("Scan for Digital Profile", qx + 16, qy + 244);
            }

            // Footer
            g.setColor(muted);
            g.setFont(new Font("SansSerif", Font.PLAIN, 16));
            String footerText = "Digital Profile Card  ·  Shared by " + safe(card.getFullName(), "Member");
            g.drawString(footerText, 54, h - 38);

            if (isPresent(card.getOrganizationName())) {
                g.setColor(fg);
                g.setFont(new Font("SansSerif", Font.BOLD, 17));
                FontMetrics fOrg = g.getFontMetrics();
                g.drawString(card.getOrganizationName(), w - 54 - fOrg.stringWidth(card.getOrganizationName()), h - 38);
            }
        } finally {
            g.dispose();
        }

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(img, "png", baos);
            return baos.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to encode profile card PNG", ex);
        }
    }

    private static BufferedImage loadLocalAvatar(String avatarUrl) {
        if (!isPresent(avatarUrl) || !avatarUrl.startsWith("/uploads/avatars/")) {
            return null;
        }
        String fileName = avatarUrl.substring("/uploads/avatars/".length());
        if (fileName.isBlank() || fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
            return null;
        }
        try {
            Path root = Paths.get("uploads", "avatars").toAbsolutePath().normalize();
            Path target = root.resolve(fileName).normalize();
            if (!target.startsWith(root) || !Files.isRegularFile(target)) {
                return null;
            }
            return ImageIO.read(target.toFile());
        } catch (Exception ex) {
            return null;
        }
    }

    private static List<String> wrap(String text, int maxChars) {
        List<String> lines = new ArrayList<>();
        String[] words = text.trim().split("\\s+");
        StringBuilder cur = new StringBuilder();
        for (String word : words) {
            if (cur.length() + word.length() + 1 > maxChars && !cur.isEmpty()) {
                lines.add(cur.toString());
                cur = new StringBuilder();
            }
            if (!cur.isEmpty()) cur.append(' ');
            cur.append(word);
        }
        if (!cur.isEmpty()) lines.add(cur.toString());
        return lines;
    }

    private static boolean isPresent(String s) {
        return s != null && !s.isBlank();
    }

    private static String safe(String s, String fallback) {
        return isPresent(s) ? s.trim() : fallback;
    }

    private static String joinNonBlank(String a, String b) {
        boolean ha = isPresent(a);
        boolean hb = isPresent(b);
        if (ha && hb) return a.trim() + "  ·  " + b.trim();
        return ha ? a.trim() : (hb ? b.trim() : "");
    }
}
