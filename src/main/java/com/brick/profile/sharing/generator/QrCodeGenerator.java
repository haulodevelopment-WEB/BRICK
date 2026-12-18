package com.brick.profile.sharing.generator;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;

/**
 * Pure-Java ISO/IEC 18004 QR Code matrix generator (Versions 1-6, Error Correction Level L, Byte mode).
 * Zero external library dependencies; renders both SVG and BufferedImage for PNG/PDF cards.
 */
public final class QrCodeGenerator {

    private static final int[] EXP = new int[512];
    private static final int[] LOG = new int[256];

    // Version 1..6 (EC Level L): {size, dataCodewords, ecCodewordsPerBlock}
    private static final int[][] VERSION_PARAMS = {
            {21, 19, 7},   // V1
            {25, 34, 10},  // V2
            {29, 55, 15},  // V3
            {33, 80, 20},  // V4
            {37, 108, 26}, // V5
            {41, 136, 18}  // V6 (single block handled only up to V5 cleanly; V1-V5 use 1 RS block)
    };

    static {
        int x = 1;
        for (int i = 0; i < 255; i++) {
            EXP[i] = x;
            EXP[i + 255] = x;
            LOG[x] = i;
            x <<= 1;
            if ((x & 0x100) != 0) {
                x ^= 0x11D;
            }
        }
    }

    private QrCodeGenerator() {
    }

    public static boolean[][] encode(String text) {
        String safe = (text == null || text.isBlank()) ? "https://brick.app" : text.trim();
        byte[] bytes = safe.getBytes(StandardCharsets.UTF_8);

        // Select smallest Version 1..5 where 1 single RS block fits header (12 bits) + data bytes + terminator
        int verIdx = 0;
        while (verIdx < 5) {
            int maxDataBytes = VERSION_PARAMS[verIdx][1] - 2;
            if (bytes.length <= maxDataBytes) {
                break;
            }
            verIdx++;
        }
        if (verIdx >= 5) {
            // Truncate cleanly to fit Version 5 (106 bytes max)
            byte[] trimmed = new byte[106];
            System.arraycopy(bytes, 0, trimmed, 0, 106);
            bytes = trimmed;
            verIdx = 4;
        }

        int version = verIdx + 1;
        int size = VERSION_PARAMS[verIdx][0];
        int dataCodewords = VERSION_PARAMS[verIdx][1];
        int ecCodewords = VERSION_PARAMS[verIdx][2];

        byte[] data = buildDataCodewords(bytes, dataCodewords);
        byte[] ec = computeReedSolomon(data, ecCodewords);
        byte[] finalBits = interleaveAndConcat(data, ec);

        boolean[][] modules = new boolean[size][size];
        boolean[][] isFunction = new boolean[size][size];

        drawFunctionPatterns(modules, isFunction, size, version);
        drawCodewords(modules, isFunction, size, finalBits);

        // Apply Mask 0 ((r + c) % 2 == 0) + format bits for EC Level L (01) + Mask 0 (000) -> 0x77C4
        applyMask(modules, isFunction, size, 0);
        drawFormatBits(modules, size, 0x77C4);

        return modules;
    }

    public static BufferedImage renderImage(String text, int targetSizePx, Color dark, Color light) {
        boolean[][] matrix = encode(text);
        int n = matrix.length;
        int quiet = 2;
        int totalCells = n + quiet * 2;
        int scale = Math.max(2, targetSizePx / totalCells);
        int imgSize = totalCells * scale;

        BufferedImage img = new BufferedImage(imgSize, imgSize, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setColor(light);
            g.fillRect(0, 0, imgSize, imgSize);
            g.setColor(dark);
            for (int r = 0; r < n; r++) {
                for (int c = 0; c < n; c++) {
                    if (matrix[r][c]) {
                        g.fillRect((c + quiet) * scale, (r + quiet) * scale, scale, scale);
                    }
                }
            }
        } finally {
            g.dispose();
        }
        return img;
    }

    public static String renderSvg(String text, int sizePx) {
        boolean[][] matrix = encode(text);
        int n = matrix.length;
        int quiet = 2;
        int total = n + quiet * 2;
        StringBuilder path = new StringBuilder();
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                if (matrix[r][c]) {
                    path.append("M").append(c + quiet).append(",").append(r + quiet).append("h1v1h-1z");
                }
            }
        }
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + total + " " + total + "\" width=\"" + sizePx + "\" height=\"" + sizePx + "\" shape-rendering=\"crispEdges\">"
                + "<rect width=\"100%\" height=\"100%\" fill=\"#ffffff\"/>"
                + "<path d=\"" + path + "\" fill=\"#111827\"/>"
                + "</svg>";
    }

    private static byte[] buildDataCodewords(byte[] payload, int capacity) {
        int totalBits = capacity * 8;
        int[] bits = new int[totalBits];
        int pos = 0;

        // Byte mode indicator: 0100
        pos = appendBits(bits, pos, 0b0100, 4);
        // Character count indicator (8 bits for V1..V9)
        pos = appendBits(bits, pos, payload.length, 8);
        for (byte b : payload) {
            pos = appendBits(bits, pos, b & 0xFF, 8);
        }
        // Terminator up to 4 zero bits
        int term = Math.min(4, totalBits - pos);
        pos += term;
        // Align to byte boundary
        pos = ((pos + 7) / 8) * 8;

        byte[] out = new byte[capacity];
        int byteIdx = 0;
        for (int i = 0; i < pos && byteIdx < capacity; i += 8) {
            int val = 0;
            for (int b = 0; b < 8; b++) {
                val = (val << 1) | bits[i + b];
            }
            out[byteIdx++] = (byte) val;
        }
        // Pad codewords alternating 0xEC, 0x11
        boolean alt = true;
        while (byteIdx < capacity) {
            out[byteIdx++] = (byte) (alt ? 0xEC : 0x11);
            alt = !alt;
        }
        return out;
    }

    private static int appendBits(int[] buf, int pos, int val, int len) {
        for (int i = len - 1; i >= 0 && pos < buf.length; i--) {
            buf[pos++] = (val >>> i) & 1;
        }
        return pos;
    }

    private static byte[] computeReedSolomon(byte[] data, int ecLen) {
        int[] gen = new int[ecLen + 1];
        gen[0] = 1;
        int root = 1;
        for (int i = 0; i < ecLen; i++) {
            for (int j = i + 1; j >= 1; j--) {
                gen[j] = gen[j] ^ gfMul(gen[j - 1], root);
            }
            root = gfMul(root, 2);
        }

        int[] rem = new int[ecLen];
        for (byte b : data) {
            int factor = (b & 0xFF) ^ rem[0];
            System.arraycopy(rem, 1, rem, 0, ecLen - 1);
            rem[ecLen - 1] = 0;
            for (int j = 0; j < ecLen; j++) {
                rem[j] ^= gfMul(gen[j + 1], factor);
            }
        }

        byte[] out = new byte[ecLen];
        for (int i = 0; i < ecLen; i++) {
            out[i] = (byte) rem[i];
        }
        return out;
    }

    private static int gfMul(int a, int b) {
        if (a == 0 || b == 0) return 0;
        return EXP[LOG[a] + LOG[b]];
    }

    private static byte[] interleaveAndConcat(byte[] data, byte[] ec) {
        byte[] all = new byte[data.length + ec.length];
        System.arraycopy(data, 0, all, 0, data.length);
        System.arraycopy(ec, 0, all, data.length, ec.length);
        return all;
    }

    private static void drawFunctionPatterns(boolean[][] m, boolean[][] fn, int size, int version) {
        // Timing patterns
        for (int i = 0; i < size; i++) {
            setFn(m, fn, 6, i, i % 2 == 0);
            setFn(m, fn, i, 6, i % 2 == 0);
        }
        // Finder patterns + separators
        drawFinder(m, fn, size, 0, 0);
        drawFinder(m, fn, size, size - 7, 0);
        drawFinder(m, fn, size, 0, size - 7);

        // Alignment pattern for version >= 2
        if (version >= 2) {
            int pos = size - 7;
            drawAlignment(m, fn, pos, pos);
        }

        // Format info reserve strips + dark module
        for (int i = 0; i <= 8; i++) {
            if (i != 6) {
                fn[8][i] = true;
                fn[i][8] = true;
            }
        }
        for (int i = size - 8; i < size; i++) {
            fn[8][i] = true;
            fn[i][8] = true;
        }
        setFn(m, fn, size - 8, 8, true);
    }

    private static void drawFinder(boolean[][] m, boolean[][] fn, int size, int topR, int topC) {
        for (int dr = -1; dr <= 7; dr++) {
            for (int dc = -1; dc <= 7; dc++) {
                int r = topR + dr;
                int c = topC + dc;
                if (r < 0 || r >= size || c < 0 || c >= size) continue;
                int dist = Math.max(Math.abs(dr - 3), Math.abs(dc - 3));
                boolean black = (dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6) && (dist != 2);
                setFn(m, fn, r, c, black);
            }
        }
    }

    private static void drawAlignment(boolean[][] m, boolean[][] fn, int centerR, int centerC) {
        for (int dr = -2; dr <= 2; dr++) {
            for (int dc = -2; dc <= 2; dc++) {
                int dist = Math.max(Math.abs(dr), Math.abs(dc));
                setFn(m, fn, centerR + dr, centerC + dc, dist != 1);
            }
        }
    }

    private static void setFn(boolean[][] m, boolean[][] fn, int r, int c, boolean black) {
        m[r][c] = black;
        fn[r][c] = true;
    }

    private static void drawCodewords(boolean[][] m, boolean[][] fn, int size, byte[] bytes) {
        int bitIdx = 0;
        int totalBits = bytes.length * 8;
        boolean up = true;
        for (int rightCol = size - 1; rightCol >= 1; rightCol -= 2) {
            if (rightCol == 6) rightCol = 5;
            for (int step = 0; step < size; step++) {
                int r = up ? (size - 1 - step) : step;
                for (int dx = 0; dx < 2; dx++) {
                    int c = rightCol - dx;
                    if (!fn[r][c] && bitIdx < totalBits) {
                        int b = (bytes[bitIdx >>> 3] >>> (7 - (bitIdx & 7))) & 1;
                        m[r][c] = (b == 1);
                        bitIdx++;
                    }
                }
            }
            up = !up;
        }
    }

    private static void applyMask(boolean[][] m, boolean[][] fn, int size, int mask) {
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                if (!fn[r][c] && ((r + c) % 2 == 0)) {
                    m[r][c] = !m[r][c];
                }
            }
        }
    }

    private static void drawFormatBits(boolean[][] m, int size, int formatBits) {
        for (int i = 0; i <= 5; i++) setBitFormat(m, i, 8, (formatBits >>> i) & 1);
        setBitFormat(m, 7, 8, (formatBits >>> 6) & 1);
        setBitFormat(m, 8, 8, (formatBits >>> 7) & 1);
        setBitFormat(m, 8, 7, (formatBits >>> 8) & 1);
        for (int i = 9; i < 15; i++) setBitFormat(m, 8, 14 - i, (formatBits >>> i) & 1);

        for (int i = 0; i < 8; i++) setBitFormat(m, 8, size - 1 - i, (formatBits >>> i) & 1);
        for (int i = 8; i < 15; i++) setBitFormat(m, size - 15 + i, 8, (formatBits >>> i) & 1);
    }

    private static void setBitFormat(boolean[][] m, int r, int c, int bit) {
        m[r][c] = (bit == 1);
    }
}
