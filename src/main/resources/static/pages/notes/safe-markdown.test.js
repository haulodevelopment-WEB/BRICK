'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { render, sanitizeUrl } = require('./safe-markdown.js');

test('escapes <script> tags completely', () => {
  const out = render('<script>alert(1)</script>');
  assert.doesNotMatch(out, /<script/i);
  assert.match(out, /&lt;script&gt;alert\(1\)&lt;\/script&gt;/);
});

test('escapes <img onerror> and blocks markdown image syntax', () => {
  const htmlImg = render('<img src=x onerror=alert(1)>');
  assert.doesNotMatch(htmlImg, /<img/i);
  assert.match(htmlImg, /&lt;img src=x onerror=alert\(1\)&gt;/);

  const mdImg = render('![alt](https://evil.example/tracker.png)');
  assert.doesNotMatch(mdImg, /<img/i);
});

test('blocks javascript:, vbscript:, data:, and file: links', () => {
  assert.equal(sanitizeUrl('javascript:alert(1)'), null);
  assert.equal(sanitizeUrl('JAVASCRIPT:alert(1)'), null);
  assert.equal(sanitizeUrl('vbscript:msgbox(1)'), null);
  assert.equal(sanitizeUrl('data:text/html,<script>alert(1)</script>'), null);
  assert.equal(sanitizeUrl('file:///etc/passwd'), null);
  assert.equal(sanitizeUrl('//evil.example/phish'), null);

  const out = render('[click me](javascript:alert(1))');
  assert.doesNotMatch(out, /<a\s/i);
  assert.doesNotMatch(out, /javascript:/i);
  assert.match(out, /click me/);
});

test('allows safe http, https, and mailto links with rel=noopener noreferrer', () => {
  const httpsOut = render('[Brick](https://example.com/a?x=1&y=2)');
  assert.match(httpsOut, /<a href="https:\/\/example\.com\/a\?x=1&amp;y=2" target="_blank" rel="noopener noreferrer">Brick<\/a>/);

  const mailOut = render('[Email](mailto:test@example.com)');
  assert.match(mailOut, /<a href="mailto:test@example\.com" target="_blank" rel="noopener noreferrer">Email<\/a>/);
});

test('blocks nested markdown and attribute breakout tricks', () => {
  const nested = render('[[evil](javascript:alert(1))](https://example.com)');
  assert.doesNotMatch(nested, /javascript:/i);
  assert.doesNotMatch(nested, /onerror/i);

  const breakout = render('[x](https://example.com"onclick="alert(1))');
  assert.doesNotMatch(breakout, /onclick=/i);
  assert.doesNotMatch(breakout, /<a\s/i);

  const inlineCode = render('`**[x](javascript:alert(1))**`');
  assert.match(inlineCode, /<code>\*\*\[x\]\(javascript:alert\(1\)\)\*\*<\/code>/);
  assert.doesNotMatch(inlineCode, /<a\s/i);

  const sentinelSpoof = render('\u0000CODE_0\u0000 <script>alert(1)</script>');
  assert.doesNotMatch(sentinelSpoof, /<script/i);
});

test('blocks unicode, zero-width, bidi, and entity-encoded scheme tricks', () => {
  assert.equal(sanitizeUrl('java\u200Bscript:alert(1)'), null);
  assert.equal(sanitizeUrl('\uFEFFjavascript:alert(1)'), null);
  assert.equal(sanitizeUrl('java\u0000script:alert(1)'), null);
  assert.equal(sanitizeUrl('java\u202Escript:alert(1)'), null);
  assert.equal(sanitizeUrl('&#x6a;avascript:alert(1)'), null);
  assert.equal(sanitizeUrl('javascript&colon;alert(1)'), null);
  assert.equal(sanitizeUrl('\uFF4A\uFF41\uFF56\uFF41script:alert(1)'), null);

  const out = render('[sneaky](java\u200Bscript:alert(1))');
  assert.doesNotMatch(out, /<a\s/i);
  assert.doesNotMatch(out, /javascript/i);
});

test('renders checkboxes strictly read-only', () => {
  const out = render('- [ ] Todo item\n- [x] Done item');
  assert.match(out, /<input type="checkbox" disabled>/);
  assert.match(out, /<input type="checkbox" disabled checked>/);
});
