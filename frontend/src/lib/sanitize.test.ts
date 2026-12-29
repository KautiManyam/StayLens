import { describe, expect, it } from 'vitest';
import { escapeHtml, sanitizeSnippetHtml } from './sanitize';

/** Every tag left in the output must be exactly <mark> or </mark>. */
function tagsIn(html: string): string[] {
  return html.match(/<[^>]*>/g) ?? [];
}

describe('sanitizeSnippetHtml', () => {
  it('keeps plain <mark> highlights', () => {
    expect(sanitizeSnippetHtml('super <mark>quiet</mark> street and fast <mark>wifi</mark>')).toBe(
      'super <mark>quiet</mark> street and fast <mark>wifi</mark>',
    );
  });

  it('neutralises an <img onerror> payload', () => {
    const out = sanitizeSnippetHtml('nice <img src=x onerror=alert(1)> place');
    expect(out).toBe('nice &lt;img src=x onerror=alert(1)&gt; place');
    expect(tagsIn(out)).toEqual([]);
  });

  it('does not allow attributes on <mark>', () => {
    const out = sanitizeSnippetHtml('<mark onclick="alert(1)">x</mark>');
    expect(out).not.toContain('<mark onclick');
    expect(out).toBe('&lt;mark onclick=&quot;alert(1)&quot;&gt;x');
    expect(tagsIn(out)).toEqual([]);
  });

  it('rejects whitespace / attribute variants of mark', () => {
    for (const evil of ['<mark >a</mark>', '<mark/onclick=alert(1)>a</mark>', '<mark\tstyle=x>a</mark >']) {
      const out = sanitizeSnippetHtml(evil);
      for (const t of tagsIn(out)) expect(['<mark>', '</mark>']).toContain(t);
      expect(out).not.toMatch(/<mark[^>]/);
    }
  });

  it('escapes script tags and event handlers', () => {
    const out = sanitizeSnippetHtml('<script>alert(1)</script><svg onload=alert(1)><a href="javascript:x">y</a>');
    expect(tagsIn(out)).toEqual([]);
    expect(out).toContain('&lt;script&gt;');
  });

  it('cannot be tricked by splitting a tag around <mark>', () => {
    const out = sanitizeSnippetHtml('<im<mark>g src=x onerror=alert(1)></mark>');
    for (const t of tagsIn(out)) expect(['<mark>', '</mark>']).toContain(t);
    expect(out).not.toContain('<img');
    expect(out).not.toContain('<im<');
  });

  it('accepts upper-case MARK but re-emits it canonically', () => {
    expect(sanitizeSnippetHtml('<MARK>hot tub</MARK>')).toBe('<mark>hot tub</mark>');
  });

  it('balances marks: drops stray closers and closes unclosed openers', () => {
    expect(sanitizeSnippetHtml('a</mark>b<mark>c<mark>d')).toBe('ab<mark>cd</mark>');
  });

  it('keeps existing character references (backend pre-escapes) without double-escaping', () => {
    expect(sanitizeSnippetHtml('Tom &amp; Jerry&#39;s <mark>porch</mark> &lt;3')).toBe(
      'Tom &amp; Jerry&#39;s <mark>porch</mark> &lt;3',
    );
  });

  it('escapes bare ampersands and quotes', () => {
    expect(sanitizeSnippetHtml(`R&R "cozy" 'cabin' & more`)).toBe(
      'R&amp;R &quot;cozy&quot; &#39;cabin&#39; &amp; more',
    );
  });

  it('handles empty / nullish input', () => {
    expect(sanitizeSnippetHtml('')).toBe('');
    expect(sanitizeSnippetHtml(null)).toBe('');
    expect(sanitizeSnippetHtml(undefined)).toBe('');
  });
});

describe('escapeHtml', () => {
  it('escapes all markup', () => {
    expect(escapeHtml('<mark>x</mark>')).toBe('&lt;mark&gt;x&lt;/mark&gt;');
  });
});
