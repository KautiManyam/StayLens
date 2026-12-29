/**
 * Sanitiser for Evidence.snippetHtml (SPEC §8: "only render <mark> from snippets; escape everything else").
 *
 * Strategy — allow-list, not block-list:
 *  1. Split the input on *exact* `<mark>` / `</mark>` tags (case-insensitive, no attributes, no whitespace).
 *  2. HTML-escape every other byte: < > " ' and any `&` that does not begin a well-formed character
 *     reference. (The backend already escapes review text, so existing `&amp;` / `&#39;` are kept to avoid
 *     double-escaping; a character reference can only ever decode to text, never to markup.)
 *  3. Re-emit canonical `<mark>` / `</mark>`, keeping them balanced (stray closers dropped, unclosed opener
 *     closed, nested openers ignored).
 *
 * Anything else — `<mark onclick=…>`, `<img onerror=…>`, `<script>`, `<MARK class=x>` — ends up as inert text.
 * The output is the ONLY string in the app passed to dangerouslySetInnerHTML.
 */

const MARK_TAG = /<(\/?)mark>/gi;
const UNSAFE_AMP = /&(?!(?:[a-zA-Z][a-zA-Z0-9]{1,31}|#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6});)/g;

export function escapeHtml(text: string): string {
  return text
    .replace(UNSAFE_AMP, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

export function sanitizeSnippetHtml(input: string | null | undefined): string {
  if (!input) return '';
  let out = '';
  let open = false;
  let last = 0;
  for (const m of input.matchAll(MARK_TAG)) {
    out += escapeHtml(input.slice(last, m.index));
    last = m.index + m[0].length;
    const closing = m[1] === '/';
    if (!closing && !open) {
      out += '<mark>';
      open = true;
    } else if (closing && open) {
      out += '</mark>';
      open = false;
    }
    // stray </mark> or nested <mark>: dropped
  }
  out += escapeHtml(input.slice(last));
  if (open) out += '</mark>';
  return out;
}
