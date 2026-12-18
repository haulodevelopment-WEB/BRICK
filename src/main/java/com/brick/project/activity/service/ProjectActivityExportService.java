package com.brick.project.activity.service;

import com.brick.project.activity.dto.ProjectActivityJournalDto.ActivityJournalItemDto;
import com.brick.project.activity.dto.ProjectActivityJournalDto.ProjectHeaderDto;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
public class ProjectActivityExportService {

    private static final float PAGE_WIDTH = 595.28f;
    private static final float PAGE_HEIGHT = 841.89f;
    private static final float MARGIN = 44f;

    public byte[] exportCsv(ProjectHeaderDto header, List<ActivityJournalItemDto> items) {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // UTF-8 BOM for Excel compatibility
        sb.append("Date,Time,Actor,Department,Role,Category,Activity Type,Important,Mention,Title,Description,Target,Previous Value,Updated Value\n");
        for (ActivityJournalItemDto item : items) {
            sb.append(csvCell(item.getFullDate())).append(',')
              .append(csvCell(item.getTimeFormatted())).append(',')
              .append(csvCell(item.getActorName())).append(',')
              .append(csvCell(item.getActorDepartment())).append(',')
              .append(csvCell(item.getActorRoleLabel())).append(',')
              .append(csvCell(item.getCategory())).append(',')
              .append(csvCell(item.getActivityType())).append(',')
              .append(item.isImportant() ? "Yes" : "No").append(',')
              .append(item.isMention() ? "Yes" : "No").append(',')
              .append(csvCell(item.getTitle())).append(',')
              .append(csvCell(item.getDescription())).append(',')
              .append(csvCell(firstNonBlank(item.getTargetCode(), item.getTargetName(), item.getTargetType()))).append(',')
              .append(csvCell(item.getOldValue())).append(',')
              .append(csvCell(item.getNewValue())).append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] exportPdf(ProjectHeaderDto header, List<ActivityJournalItemDto> items, String filterSummary) {
        List<String> pagesContent = new ArrayList<>();
        StringBuilder currentStream = new StringBuilder();
        float[] cursorY = { PAGE_HEIGHT - MARGIN };

        // Header block
        appendText(currentStream, 18, "F2", MARGIN, cursorY[0],
                sanitize("BRICK Project Activity Report - " + safe(header.getProjectName())));
        cursorY[0] -= 20;
        appendText(currentStream, 9, "F1", MARGIN, cursorY[0],
                sanitize("Status: " + safe(header.getProjectStatus())
                        + "  |  Team: " + safe(header.getTeamName())
                        + "  |  Deadline: " + safe(header.getDueDateFormatted())
                        + "  |  Progress: " + header.getProgress() + "%"));
        cursorY[0] -= 14;
        String generated = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm").withZone(ZoneId.systemDefault()).format(Instant.now());
        appendText(currentStream, 8.5f, "F1", MARGIN, cursorY[0],
                sanitize("Generated: " + generated + "  |  Events: " + items.size()
                        + (filterSummary != null && !filterSummary.isBlank() ? "  |  Filters: " + filterSummary : "")));
        cursorY[0] -= 18;
        appendLine(currentStream, MARGIN, cursorY[0], PAGE_WIDTH - MARGIN, cursorY[0]);
        cursorY[0] -= 18;

        if (items.isEmpty()) {
            appendText(currentStream, 10, "F1", MARGIN, cursorY[0], "No project activity events matched the selected filters.");
        } else {
            for (ActivityJournalItemDto ev : items) {
                if (cursorY[0] < 85f) {
                    pagesContent.add(currentStream.toString());
                    currentStream = new StringBuilder();
                    cursorY[0] = PAGE_HEIGHT - MARGIN;
                }
                String headline = sanitize(String.format("[%s %s] %s - %s%s",
                        safe(ev.getFullDate()),
                        safe(ev.getTimeFormatted()),
                        safe(ev.getActorName()),
                        safe(ev.getTitle()),
                        ev.isImportant() ? " (IMPORTANT)" : ""));
                appendText(currentStream, 9.5f, "F2", MARGIN, cursorY[0], truncate(headline, 95));
                cursorY[0] -= 13;

                String subLine = sanitize(safe(ev.getCategory()) + " | " + safe(ev.getDescription()));
                for (String wrapped : wrapLines(subLine, 102, 2)) {
                    appendText(currentStream, 8.5f, "F1", MARGIN + 10, cursorY[0], wrapped);
                    cursorY[0] -= 11;
                }
                cursorY[0] -= 6;
            }
        }
        pagesContent.add(currentStream.toString());
        return assemblePdfDocument(pagesContent);
    }

    private byte[] assemblePdfDocument(List<String> pageStreams) {
        int pageCount = pageStreams.size();
        // Object numbering:
        // 1 = Catalog, 2 = Pages, 3 = F1 (Helvetica), 4 = F2 (Helvetica-Bold)
        // Page i (0-based): pageObj = 5 + i*2, contentObj = 6 + i*2
        List<byte[]> objects = new ArrayList<>();
        objects.add("<< /Type /Catalog /Pages 2 0 R >>".getBytes(StandardCharsets.US_ASCII));

        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < pageCount; i++) {
            kids.append(5 + i * 2).append(" 0 R ");
        }
        objects.add(("<< /Type /Pages /Kids [ " + kids + "] /Count " + pageCount + " >>").getBytes(StandardCharsets.US_ASCII));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>".getBytes(StandardCharsets.US_ASCII));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>".getBytes(StandardCharsets.US_ASCII));

        for (int i = 0; i < pageCount; i++) {
            int contentId = 6 + i * 2;
            String pageDict = String.format(java.util.Locale.US,
                    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 %.2f %.2f] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents %d 0 R >>",
                    PAGE_WIDTH, PAGE_HEIGHT, contentId);
            objects.add(pageDict.getBytes(StandardCharsets.US_ASCII));

            byte[] streamBytes = pageStreams.get(i).getBytes(StandardCharsets.ISO_8859_1);
            String streamHeader = "<< /Length " + streamBytes.length + " >>\nstream\n";
            ByteArrayOutputStream objOut = new ByteArrayOutputStream();
            objOut.writeBytes(streamHeader.getBytes(StandardCharsets.US_ASCII));
            objOut.writeBytes(streamBytes);
            objOut.writeBytes("\nendstream".getBytes(StandardCharsets.US_ASCII));
            objects.add(objOut.toByteArray());
        }

        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        pdf.writeBytes("%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII));
        List<Integer> offsets = new ArrayList<>();
        offsets.add(0);
        for (int idx = 0; idx < objects.size(); idx++) {
            offsets.add(pdf.size());
            pdf.writeBytes(((idx + 1) + " 0 obj\n").getBytes(StandardCharsets.US_ASCII));
            pdf.writeBytes(objects.get(idx));
            pdf.writeBytes("\nendobj\n".getBytes(StandardCharsets.US_ASCII));
        }

        int xrefStart = pdf.size();
        StringBuilder xref = new StringBuilder();
        xref.append("xref\n0 ").append(objects.size() + 1).append('\n');
        xref.append("0000000000 65535 f \n");
        for (int i = 1; i <= objects.size(); i++) {
            xref.append(String.format(java.util.Locale.US, "%010d 00000 n \n", offsets.get(i)));
        }
        xref.append("trailer\n<< /Size ").append(objects.size() + 1).append(" /Root 1 0 R >>\nstartxref\n")
                .append(xrefStart).append("\n%%EOF\n");
        pdf.writeBytes(xref.toString().getBytes(StandardCharsets.US_ASCII));
        return pdf.toByteArray();
    }

    private static void appendText(StringBuilder sb, float size, String font, float x, float y, String text) {
        sb.append("BT /").append(font).append(' ').append(size).append(" Tf ")
          .append(String.format(java.util.Locale.US, "%.2f %.2f Td (", x, y))
          .append(pdfEscape(text)).append(") Tj ET\n");
    }

    private static void appendLine(StringBuilder sb, float x1, float y1, float x2, float y2) {
        sb.append("0.75 w 0.85 0.85 0.85 RG ")
          .append(String.format(java.util.Locale.US, "%.2f %.2f m %.2f %.2f l S\n", x1, y1, x2, y2));
    }

    private static String pdfEscape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }

    private static String sanitize(String s) {
        if (s == null) return "";
        return s.replace('\u2192', '>').replace('\u2022', '-').replace('\u00B7', '|')
                .replaceAll("[^\\x20-\\x7E]", " ").replaceAll("\\s+", " ").trim();
    }

    private static List<String> wrapLines(String text, int maxChars, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isBlank()) return lines;
        String remaining = text;
        while (!remaining.isEmpty() && lines.size() < maxLines) {
            if (remaining.length() <= maxChars) {
                lines.add(remaining);
                break;
            }
            int cut = remaining.lastIndexOf(' ', maxChars);
            if (cut <= 0) cut = maxChars;
            lines.add(remaining.substring(0, cut).trim());
            remaining = remaining.substring(cut).trim();
        }
        return lines;
    }

    private static String csvCell(String val) {
        if (val == null) return "\"\"";
        String safeVal = val;
        if (!safeVal.isEmpty()) {
            char first = safeVal.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                safeVal = "'" + safeVal;
            }
        }
        return "\"" + safeVal.replace("\"", "\"\"") + "\"";
    }

    private static String safe(String val) {
        return val != null ? val : "";
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v;
        }
        return "";
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
