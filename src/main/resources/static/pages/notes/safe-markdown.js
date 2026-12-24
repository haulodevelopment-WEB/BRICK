/**
 * Brick — Escape-first Safe Markdown Renderer (safe-markdown.js)
 *
 * Security guarantees:
 * 1. Escapes ALL HTML special characters (& < > " ') BEFORE applying any Markdown rules.
 * 2. Never emits raw HTML, <script>, <iframe>, or <img> tags (image syntax renders as plain text).
 * 3. Links allow ONLY http://, https://, and mailto: after stripping control, zero-width,
 *    bidi, and Unicode whitespace characters. Every link gets target="_blank" rel="noopener noreferrer".
 * 4. Checkboxes render strictly read-only (<input type="checkbox" disabled>).
 * 5. Works in both browsers (window.SafeMarkdown) and Node (module.exports for node --test).
 */
(function (root, factory) {
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = factory();
  } else {
    root.SafeMarkdown = factory();
  }
})(typeof globalThis !== 'undefined' ? globalThis : this, function () {
  'use strict';

  function escapeHtml(str) {
    return String(str ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  // Strip ASCII controls, DEL, zero-width, bidi overrides, BOM, and Unicode whitespace around scheme checks
  function stripHiddenChars(str) {
    return String(str ?? '').replace(
      /[\u0000-\u001F\u007F-\u009F\u00AD\u200B-\u200F\u2028-\u202F\u2060-\u206F\uFEFF]/g,
      ''
    );
  }

  function sanitizeUrl(escapedRawUrl) {
    if (!escapedRawUrl) return null;
    // Restore only &amp; back to & for query strings; reject any other entity tricks (e.g. &#x6a;avascript:)
    const candidateRaw = String(escapedRawUrl).replace(/&amp;/g, '&');
    if (/&(?:#\d+|#x[0-9a-fA-F]+|[a-zA-Z]+);/.test(candidateRaw)) {
      return null;
    }

    // Remove hidden/bidi/zero-width/control characters before scheme validation
    const cleaned = stripHiddenChars(candidateRaw).trim();
    if (!cleaned) return null;

    // Reject whitespace, control chars, or backslashes inside the scheme portion
    const colonIdx = cleaned.indexOf(':');
    if (colonIdx === -1) return null;
    const scheme = cleaned.slice(0, colonIdx).toLowerCase();
    // Reject fullwidth / homoglyph / padded schemes — must match exact ASCII allowlist
    if (scheme !== 'http' && scheme !== 'https' && scheme !== 'mailto') {
      return null;
    }
    if (scheme === 'http' || scheme === 'https') {
      if (!cleaned.toLowerCase().startsWith(scheme + '://')) {
        return null;
      }
      // Guard against empty host or whitespace/quotes in URL
      const afterProto = cleaned.slice(scheme.length + 3);
      if (!afterProto || /^[/\\]/.test(afterProto)) {
        return null;
      }
    }
    if (/[<>"'\\`\s]/.test(cleaned)) {
      return null;
    }
    return escapeHtml(cleaned);
  }

  function applyInlineFormatting(escapedLine) {
    // 1. Protect inline code spans first so nested markdown/links inside backticks stay literal
    const codeTokens = [];
    let out = escapedLine.replace(/`([^`\n]+)`/g, (_, code) => {
      const idx = codeTokens.length;
      codeTokens.push(`<code>${code}</code>`);
      return `\u0000CODE_${idx}\u0000`;
    });

    // 2. Render safe links ONLY (never images: negative lookbehind for '!')
    // Reject nested brackets/parentheses tricks by matching flat non-nested label/url
    const linkTokens = [];
    out = out.replace(/(^|[^!])\[([^\[\]\n]+)\]\(([^()\s]+)\)/g, (match, prefix, label, rawUrl) => {
      const safeHref = sanitizeUrl(rawUrl);
      if (!safeHref) {
        return `${prefix}${label}`;
      }
      const idx = linkTokens.length;
      const formattedLabel = applyEmphasis(label);
      linkTokens.push(`<a href="${safeHref}" target="_blank" rel="noopener noreferrer">${formattedLabel}</a>`);
      return `${prefix}\u0000LINK_${idx}\u0000`;
    });

    // 3. Emphasis (bold before italic)
    out = applyEmphasis(out);

    // 4. Restore link and code tokens
    out = out.replace(/\u0000LINK_(\d+)\u0000/g, (_, i) => linkTokens[Number(i)] || '');
    out = out.replace(/\u0000CODE_(\d+)\u0000/g, (_, i) => codeTokens[Number(i)] || '');
    return out;
  }

  function applyEmphasis(str) {
    let out = str.replace(/\*\*([^\n*]+?)\*\*/g, '<strong>$1</strong>');
    out = out.replace(/(^|[^\w*])\*([^\n*]+?)\*(?!\w)/g, '$1<em>$2</em>');
    return out;
  }

  function render(rawMarkdown) {
    if (!rawMarkdown) return '';
    // Normalize CRLF -> LF, strip null bytes so our internal placeholder sentinel can never be spoofed
    const normalized = String(rawMarkdown)
      .replace(/\r\n/g, '\n')
      .replace(/\r/g, '\n')
      .replace(/\u0000/g, '');

    // Extract fenced code blocks after escaping everything FIRST
    const escapedAll = escapeHtml(normalized);
    const fencedBlocks = [];
    const withBlocksReplaced = escapedAll.replace(
      /```[^\n]*\n([\s\S]*?)```/g,
      (_, body) => {
        const idx = fencedBlocks.length;
        fencedBlocks.push(`<pre><code>${body.replace(/\n$/, '')}</code></pre>`);
        return `\n\u0000BLOCK_${idx}\u0000\n`;
      }
    );

    const lines = withBlocksReplaced.split('\n');
    const html = [];
    let listMode = null; // 'ul' | 'ol' | null

    function closeList() {
      if (listMode) {
        html.push(`</${listMode}>`);
        listMode = null;
      }
    }

    for (let i = 0; i < lines.length; i++) {
      const line = lines[i];
      const trimmed = line.trim();

      if (!trimmed) {
        closeList();
        continue;
      }

      const blockMatch = trimmed.match(/^\u0000BLOCK_(\d+)\u0000$/);
      if (blockMatch) {
        closeList();
        html.push(fencedBlocks[Number(blockMatch[1])] || '');
        continue;
      }

      // Headings (# to ###)
      const hMatch = trimmed.match(/^(#{1,3})\s+(.*)$/);
      if (hMatch) {
        closeList();
        const level = hMatch[1].length;
        html.push(`<h${level}>${applyInlineFormatting(hMatch[2])}</h${level}>`);
        continue;
      }

      // Horizontal rule
      if (/^(?:---|\*\*\*)$/.test(trimmed)) {
        closeList();
        html.push('<hr>');
        continue;
      }

      // Blockquote (escaped '>' is '&gt;')
      const bqMatch = trimmed.match(/^&gt;\s?(.*)$/);
      if (bqMatch) {
        closeList();
        html.push(`<blockquote>${applyInlineFormatting(bqMatch[1])}</blockquote>`);
        continue;
      }

      // Read-only checkbox list item: - [ ] / - [x]
      const chkMatch = line.match(/^\s*[-*+]\s+\[([ xX])\]\s+(.*)$/);
      if (chkMatch) {
        if (listMode !== 'ul') {
          closeList();
          html.push('<ul class="sm-checklist">');
          listMode = 'ul';
        }
        const checked = chkMatch[1].toLowerCase() === 'x' ? ' checked' : '';
        html.push(`<li class="sm-check-item"><input type="checkbox" disabled${checked}> <span>${applyInlineFormatting(chkMatch[2])}</span></li>`);
        continue;
      }

      // Unordered list item
      const ulMatch = line.match(/^\s*[-*+]\s+(.*)$/);
      if (ulMatch) {
        if (listMode !== 'ul') {
          closeList();
          html.push('<ul>');
          listMode = 'ul';
        }
        html.push(`<li>${applyInlineFormatting(ulMatch[1])}</li>`);
        continue;
      }

      // Ordered list item
      const olMatch = line.match(/^\s*\d+\.\s+(.*)$/);
      if (olMatch) {
        if (listMode !== 'ol') {
          closeList();
          html.push('<ol>');
          listMode = 'ol';
        }
        html.push(`<li>${applyInlineFormatting(olMatch[1])}</li>`);
        continue;
      }

      closeList();
      html.push(`<p>${applyInlineFormatting(line)}</p>`);
    }

    closeList();
    return html.join('\n');
  }

  return { render, escapeHtml, sanitizeUrl };
});
