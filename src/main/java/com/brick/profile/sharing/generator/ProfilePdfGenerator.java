package com.brick.profile.sharing.generator;

import com.brick.profile.sharing.dto.ProfileSharingDto.ProfileSnapshotData;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Self-contained PDF 1.4 generator for BRICK Detailed Profile Documents and printable Profile Cards.
 * Builds standards-compliant binary PDF content streams with multi-page layout and theme accents.
 */
public final class ProfilePdfGenerator {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH);

    private ProfilePdfGenerator() {
    }

    public static byte[] generateDetailedDocumentPdf(
            ProfileSnapshotData data,
            String documentTitle,
            String theme,
            String pageFormat,
            boolean includeBranding) {

        boolean letter = "LETTER".equalsIgnoreCase(pageFormat);
        int width = letter ? 612 : 595;
        int height = letter ? 792 : 842;

        boolean darkHeader = "SLATE_DARK".equalsIgnoreCase(theme);
        boolean limeHeader = "BRICK_LIME".equalsIgnoreCase(theme);

        List<StringBuilder> pages = new ArrayList<>();
        StringBuilder stream = new StringBuilder();
        pages.add(stream);

        // Top accent header banner
        if (darkHeader) {
            fillRect(stream, 0, height - 122, width, 122, 0.09, 0.12, 0.18);
            text(stream, "F2", 20, 44, height - 48, 1.0, 1.0, 1.0, data.getFullName());
            text(stream, "F1", 11, 44, height - 68, 0.86, 0.95, 0.28,
                    joinParts(data.getJobTitle(), data.getDepartmentName(), data.getOrganizationName()));
            if (includeBranding) {
                text(stream, "F2", 11, width - 165, height - 44, 0.87, 0.95, 0.28, "brick.");
                text(stream, "F1", 9, width - 165, height - 58, 0.82, 0.85, 0.90, safeText(documentTitle, "Professional Profile"));
            }
        } else if (limeHeader) {
            fillRect(stream, 0, height - 122, width, 122, 0.87, 0.95, 0.28);
            text(stream, "F2", 20, 44, height - 48, 0.08, 0.11, 0.15, data.getFullName());
            text(stream, "F1", 11, 44, height - 68, 0.18, 0.22, 0.28,
                    joinParts(data.getJobTitle(), data.getDepartmentName(), data.getOrganizationName()));
            if (includeBranding) {
                text(stream, "F2", 11, width - 165, height - 44, 0.08, 0.11, 0.15, "brick.");
                text(stream, "F1", 9, width - 165, height - 58, 0.20, 0.24, 0.29, safeText(documentTitle, "Professional Profile"));
            }
        } else {
            // EXECUTIVE_LIGHT
            fillRect(stream, 0, height - 122, width, 122, 0.98, 0.97, 0.94);
            fillRect(stream, 0, height - 124, width, 2, 0.85, 0.84, 0.80);
            fillRect(stream, 44, height - 86, 46, 46, 0.10, 0.13, 0.18);
            text(stream, "F2", 16, 54, height - 69, 0.87, 0.95, 0.28, safeText(data.getInitials(), "BR"));
            text(stream, "F2", 20, 104, height - 54, 0.08, 0.11, 0.15, data.getFullName());
            text(stream, "F1", 11, 104, height - 74, 0.32, 0.36, 0.42,
                    joinParts(data.getJobTitle(), data.getDepartmentName(), data.getOrganizationName()));
            if (includeBranding) {
                text(stream, "F2", 12, width - 160, height - 50, 0.08, 0.11, 0.15, "brick.");
                text(stream, "F1", 9, width - 160, height - 66, 0.35, 0.38, 0.44, safeText(documentTitle, "Professional Profile"));
            }
        }

        if (isPresent(data.getAccountStatus())) {
            text(stream, "F1", 9, 44, height - 104, 0.28, 0.33, 0.40,
                    "Status: " + data.getAccountStatus()
                            + (isPresent(data.getOrganizationName()) ? "  |  Organization: " + data.getOrganizationName() : ""));
        }

        int y = height - 156;
        int sectionNum = 1;

        if (isPresent(data.getProfessionalSummary())) {
            y = ensureSpace(pages, width, height, y, 70);
            stream = pages.get(pages.size() - 1);
            y = drawSectionHeader(stream, sectionNum++, "Professional Introduction", y, width);
            y = drawWrappedParagraph(stream, data.getProfessionalSummary(), 44, y, width - 88, 10, 15);
            y -= 10;
        }

        if (anyPresent(data.getWorkEmail(), data.getPhoneNumber(), data.getWorkLocation(), data.getWebsiteOrLinkedIn(), data.getOrganizationName())) {
            y = ensureSpace(pages, width, height, y, 90);
            stream = pages.get(pages.size() - 1);
            y = drawSectionHeader(stream, sectionNum++, "Contact Information", y, width);
            y = drawBulletIfPresent(stream, "Email", data.getWorkEmail(), y);
            y = drawBulletIfPresent(stream, "Phone", data.getPhoneNumber(), y);
            y = drawBulletIfPresent(stream, "Organization", data.getOrganizationName(), y);
            y = drawBulletIfPresent(stream, "Location", data.getWorkLocation(), y);
            y = drawBulletIfPresent(stream, "Website / LinkedIn", data.getWebsiteOrLinkedIn(), y);
            y -= 8;
        }

        if (anyPresent(data.getJobTitle(), data.getDepartmentName(), data.getEmploymentType(), data.getJoiningDate())) {
            y = ensureSpace(pages, width, height, y, 90);
            stream = pages.get(pages.size() - 1);
            y = drawSectionHeader(stream, sectionNum++, "Employment Information", y, width);
            y = drawBulletIfPresent(stream, "Designation", data.getJobTitle(), y);
            y = drawBulletIfPresent(stream, "Department", data.getDepartmentName(), y);
            y = drawBulletIfPresent(stream, "Employment type", data.getEmploymentType(), y);
            y = drawBulletIfPresent(stream, "Joined", data.getJoiningDate(), y);
            y -= 8;
        }

        if (anyPresent(data.getAccessRoleName(), data.getTeamResponsibility(), data.getReportingManagerName())) {
            y = ensureSpace(pages, width, height, y, 75);
            stream = pages.get(pages.size() - 1);
            y = drawSectionHeader(stream, sectionNum++, "Organizational Position", y, width);
            y = drawBulletIfPresent(stream, "Access role", data.getAccessRoleName(), y);
            y = drawBulletIfPresent(stream, "Team responsibility", data.getTeamResponsibility(), y);
            y = drawBulletIfPresent(stream, "Reporting manager", data.getReportingManagerName(), y);
            y -= 8;
        }

        if ((data.getSkills() != null && !data.getSkills().isEmpty())
                || (data.getCertifications() != null && !data.getCertifications().isEmpty())) {
            y = ensureSpace(pages, width, height, y, 80);
            stream = pages.get(pages.size() - 1);
            y = drawSectionHeader(stream, sectionNum++, "Skills and Expertise", y, width);
            if (data.getSkills() != null) {
                for (String sk : data.getSkills()) {
                    y = ensureSpace(pages, width, height, y, 22);
                    stream = pages.get(pages.size() - 1);
                    text(stream, "F1", 10, 52, y, 0.16, 0.20, 0.26, "- " + sk);
                    y -= 15;
                }
            }
            if (data.getCertifications() != null) {
                for (String cert : data.getCertifications()) {
                    y = ensureSpace(pages, width, height, y, 22);
                    stream = pages.get(pages.size() - 1);
                    text(stream, "F1", 10, 52, y, 0.16, 0.20, 0.26, "- Certification: " + cert);
                    y -= 15;
                }
            }
            y -= 8;
        }

        if (data.getTotalProjects() != null || data.getCompletedTasks() != null || data.getOnTimeDeliveryPercent() != null) {
            y = ensureSpace(pages, width, height, y, 85);
            stream = pages.get(pages.size() - 1);
            y = drawSectionHeader(stream, sectionNum++, "Work Summary", y, width);
            if (data.getTotalProjects() != null) {
                y = drawBulletIfPresent(stream, "Projects", String.valueOf(data.getTotalProjects()), y);
            }
            if (data.getCompletedTasks() != null) {
                y = drawBulletIfPresent(stream, "Tasks completed", String.valueOf(data.getCompletedTasks()), y);
            }
            if (data.getOnTimeDeliveryPercent() != null) {
                y = drawBulletIfPresent(stream, "On-time delivery", data.getOnTimeDeliveryPercent() + "%", y);
            }
            y = drawBulletIfPresent(stream, "Average task completion", data.getAvgTaskCompletionTime(), y);
            y -= 8;
        }

        if (data.getAchievements() != null && !data.getAchievements().isEmpty()) {
            y = ensureSpace(pages, width, height, y, 70);
            stream = pages.get(pages.size() - 1);
            y = drawSectionHeader(stream, sectionNum, "Achievements & Milestones", y, width);
            for (String ach : data.getAchievements()) {
                y = ensureSpace(pages, width, height, y, 22);
                stream = pages.get(pages.size() - 1);
                y = drawWrappedParagraph(stream, "- " + ach, 52, y, width - 96, 10, 15);
            }
        }

        String footerDate = LocalDate.now().format(DATE_FMT);
        for (int p = 0; p < pages.size(); p++) {
            StringBuilder ps = pages.get(p);
            fillRect(ps, 44, 42, width - 88, 1, 0.86, 0.85, 0.82);
            text(ps, "F1", 8, 44, 28, 0.44, 0.47, 0.52,
                    "BRICK · Professional Profile · Generated on " + footerDate);
            text(ps, "F1", 8, width - 86, 28, 0.44, 0.47, 0.52,
                    "Page " + (p + 1) + " of " + pages.size());
        }

        return assemblePdf(pages, width, height);
    }

    public static byte[] generateCardPdf(
            ProfileSnapshotData card,
            String template,
            String qrTargetUrl,
            boolean includeBranding) {
        int width = 595;
        int height = 842;
        StringBuilder stream = new StringBuilder();

        fillRect(stream, 0, 0, width, height, 0.98, 0.97, 0.95);
        int cardX = 58;
        int cardY = 260;
        int cardW = 480;
        int cardH = 290;

        boolean dark = "MIDNIGHT_SLATE".equalsIgnoreCase(template);
        boolean lime = "BRICK_LIME".equalsIgnoreCase(template);

        if (dark) {
            fillRect(stream, cardX, cardY, cardW, cardH, 0.09, 0.12, 0.18);
        } else if (lime) {
            fillRect(stream, cardX, cardY, cardW, cardH, 0.87, 0.95, 0.28);
        } else {
            fillRect(stream, cardX, cardY, cardW, cardH, 1.0, 1.0, 1.0);
        }
        strokeRect(stream, cardX, cardY, cardW, cardH, 0.80, 0.79, 0.75);

        double r = dark ? 1.0 : 0.08;
        double g = dark ? 1.0 : 0.10;
        double b = dark ? 1.0 : 0.14;
        double sr = dark ? 0.80 : 0.35;
        double sg = dark ? 0.84 : 0.39;
        double sb = dark ? 0.90 : 0.45;

        if (includeBranding) {
            text(stream, "F2", 14, cardX + 28, cardY + cardH - 34, dark ? 0.87 : r, dark ? 0.95 : g, dark ? 0.28 : b, "brick.");
            text(stream, "F1", 8, cardX + 74, cardY + cardH - 33, sr, sg, sb, "Verified in BRICK");
        }

        fillRect(stream, cardX + 28, cardY + cardH - 102, 46, 46, dark ? 0.87 : 0.09, dark ? 0.95 : 0.12, dark ? 0.28 : 0.18);
        text(stream, "F2", 16, cardX + 38, cardY + cardH - 85, dark ? 0.09 : 0.87, dark ? 0.12 : 0.95, dark ? 0.18 : 0.28, safeText(card.getInitials(), "BR"));

        text(stream, "F2", 18, cardX + 86, cardY + cardH - 76, r, g, b, card.getFullName());
        text(stream, "F1", 11, cardX + 86, cardY + cardH - 94, sr, sg, sb,
                joinParts(card.getJobTitle(), card.getDepartmentName(), card.getOrganizationName()));

        int infoY = cardY + cardH - 134;
        if (isPresent(card.getWorkEmail())) {
            text(stream, "F1", 10, cardX + 28, infoY, r, g, b, card.getWorkEmail());
            infoY -= 16;
        }
        if (isPresent(card.getPhoneNumber())) {
            text(stream, "F1", 10, cardX + 28, infoY, sr, sg, sb, card.getPhoneNumber());
            infoY -= 16;
        }
        if (isPresent(card.getProfessionalSummary())) {
            drawWrappedParagraphColor(stream, card.getProfessionalSummary(), cardX + 28, infoY, 270, 9, 13, sr, sg, sb);
        }

        // Render QR vector modules cleanly on right side if QR target URL provided
        if (isPresent(qrTargetUrl)) {
            boolean[][] qr = QrCodeGenerator.encode(qrTargetUrl);
            int n = qr.length;
            double cell = 96.0 / (n + 4);
            double qx = cardX + cardW - 126;
            double qy = cardY + 56;
            fillRect(stream, qx - 6, qy - 6, 108, 108, 1.0, 1.0, 1.0);
            for (int row = 0; row < n; row++) {
                for (int col = 0; col < n; col++) {
                    if (qr[row][col]) {
                        double rx = qx + (col + 2) * cell;
                        double ry = qy + (n - 1 - row + 2) * cell;
                        fillRect(stream, rx, ry, cell, cell, 0.06, 0.08, 0.12);
                    }
                }
            }
            text(stream, "F1", 7, (int) qx + 6, (int) qy - 16, sr, sg, sb, "Scan for BRICK Profile");
        }

        text(stream, "F1", 8, cardX + 28, cardY + 22, sr, sg, sb,
                "Professional profile · Shared by " + safeText(card.getFullName(), "Member"));

        return assemblePdf(List.of(stream), width, height);
    }

    private static int drawSectionHeader(StringBuilder s, int idx, String title, int y, int width) {
        String label = String.format("%02d. %s", idx, title);
        text(s, "F2", 12, 44, y, 0.09, 0.12, 0.18, label);
        fillRect(s, 44, y - 5, width - 88, 1, 0.87, 0.87, 0.85);
        return y - 22;
    }

    private static int drawBulletIfPresent(StringBuilder s, String label, String val, int y) {
        if (!isPresent(val)) return y;
        text(s, "F2", 10, 52, y, 0.22, 0.25, 0.30, label + ":");
        text(s, "F1", 10, 175, y, 0.16, 0.20, 0.26, val);
        return y - 16;
    }

    private static int drawWrappedParagraph(StringBuilder s, String text, int x, int y, int maxWidthPt, int fontSize, int lineHeight) {
        return drawWrappedParagraphColor(s, text, x, y, maxWidthPt, fontSize, lineHeight, 0.18, 0.22, 0.28);
    }

    private static int drawWrappedParagraphColor(
            StringBuilder s, String txt, int x, int y, int maxWidthPt, int fontSize, int lineHeight,
            double r, double g, double b) {
        if (!isPresent(txt)) return y;
        int approxCharsPerLine = Math.max(24, maxWidthPt / Math.max(4, (int) (fontSize * 0.52)));
        String[] words = txt.trim().split("\\s+");
        StringBuilder line = new StringBuilder();
        for (String w : words) {
            if (line.length() + w.length() + 1 > approxCharsPerLine && !line.isEmpty()) {
                text(s, "F1", fontSize, x, y, r, g, b, line.toString());
                y -= lineHeight;
                line = new StringBuilder();
            }
            if (!line.isEmpty()) line.append(' ');
            line.append(w);
        }
        if (!line.isEmpty()) {
            text(s, "F1", fontSize, x, y, r, g, b, line.toString());
            y -= lineHeight;
        }
        return y;
    }

    private static int ensureSpace(List<StringBuilder> pages, int width, int height, int y, int needed) {
        if (y - needed >= 68) return y;
        StringBuilder next = new StringBuilder();
        pages.add(next);
        return height - 64;
    }

    private static void fillRect(StringBuilder s, double x, double y, double w, double h, double r, double g, double b) {
        s.append(String.format(Locale.US, "q %.3f %.3f %.3f rg %.2f %.2f %.2f %.2f re f Q%n", r, g, b, x, y, w, h));
    }

    private static void strokeRect(StringBuilder s, double x, double y, double w, double h, double r, double g, double b) {
        s.append(String.format(Locale.US, "q %.3f %.3f %.3f RG 1 w %.2f %.2f %.2f %.2f re S Q%n", r, g, b, x, y, w, h));
    }

    private static void text(StringBuilder s, String font, int size, int x, int y, double r, double g, double b, String content) {
        if (!isPresent(content)) return;
        s.append(String.format(Locale.US, "BT /%s %d Tf %.3f %.3f %.3f rg 1 0 0 1 %d %d Tm (%s) Tj ET%n",
                font, size, r, g, b, x, y, escapePdf(content)));
    }

    private static String escapePdf(String raw) {
        StringBuilder sb = new StringBuilder();
        for (char c : raw.toCharArray()) {
            char normalized = c;
            if (normalized == '·') normalized = '-';
            else if (normalized > 126 || normalized < 32) normalized = ' ';
            if (normalized == '\\' || normalized == '(' || normalized == ')') {
                sb.append('\\').append(normalized);
            } else {
                sb.append(normalized);
            }
        }
        return sb.toString();
    }

    private static byte[] assemblePdf(List<StringBuilder> pageStreams, int width, int height) {
        List<byte[]> objects = new ArrayList<>();
        // Obj 1: Catalog
        // Obj 2: Pages
        // Obj 3: F1 Helvetica
        // Obj 4: F2 Helvetica-Bold
        int pageCount = pageStreams.size();
        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < pageCount; i++) {
            int pageObjId = 5 + i * 2;
            if (i > 0) kids.append(' ');
            kids.append(pageObjId).append(" 0 R");
        }
        objects.add("<< /Type /Catalog /Pages 2 0 R >>".getBytes(StandardCharsets.US_ASCII));
        objects.add(("<< /Type /Pages /Kids [ " + kids + " ] /Count " + pageCount + " >>").getBytes(StandardCharsets.US_ASCII));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>".getBytes(StandardCharsets.US_ASCII));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>".getBytes(StandardCharsets.US_ASCII));

        for (int i = 0; i < pageCount; i++) {
            int pageObjId = 5 + i * 2;
            int contentObjId = pageObjId + 1;
            String pageDict = String.format(Locale.US,
                    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 %d %d] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents %d 0 R >>",
                    width, height, contentObjId);
            objects.add(pageDict.getBytes(StandardCharsets.US_ASCII));

            byte[] contentBytes = pageStreams.get(i).toString().getBytes(StandardCharsets.ISO_8859_1);
            ByteArrayOutputStream cBuf = new ByteArrayOutputStream();
            cBuf.writeBytes(("<< /Length " + contentBytes.length + " >>\nstream\n").getBytes(StandardCharsets.US_ASCII));
            cBuf.writeBytes(contentBytes);
            cBuf.writeBytes("\nendstream".getBytes(StandardCharsets.US_ASCII));
            objects.add(cBuf.toByteArray());
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes("%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII));
        List<Integer> offsets = new ArrayList<>();
        for (int i = 0; i < objects.size(); i++) {
            offsets.add(out.size());
            out.writeBytes(((i + 1) + " 0 obj\n").getBytes(StandardCharsets.US_ASCII));
            out.writeBytes(objects.get(i));
            out.writeBytes("\nendobj\n".getBytes(StandardCharsets.US_ASCII));
        }

        int xrefPos = out.size();
        out.writeBytes(("xref\n0 " + (objects.size() + 1) + "\n").getBytes(StandardCharsets.US_ASCII));
        out.writeBytes("0000000000 65535 f \n".getBytes(StandardCharsets.US_ASCII));
        for (int off : offsets) {
            out.writeBytes(String.format(Locale.US, "%010d 00000 n \n", off).getBytes(StandardCharsets.US_ASCII));
        }
        out.writeBytes(("trailer\n<< /Size " + (objects.size() + 1) + " /Root 1 0 R >>\nstartxref\n" + xrefPos + "\n%%EOF\n")
                .getBytes(StandardCharsets.US_ASCII));
        return out.toByteArray();
    }

    private static boolean isPresent(String s) {
        return s != null && !s.isBlank();
    }

    private static boolean anyPresent(String... vals) {
        for (String v : vals) {
            if (isPresent(v)) return true;
        }
        return false;
    }

    private static String safeText(String s, String fallback) {
        return isPresent(s) ? s.trim() : fallback;
    }

    private static String joinParts(String... parts) {
        List<String> list = new ArrayList<>();
        for (String p : parts) {
            if (isPresent(p)) list.add(p.trim());
        }
        return String.join("  |  ", list);
    }
}
