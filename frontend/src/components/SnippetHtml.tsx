import { sanitizeSnippetHtml } from '../lib/sanitize';

/**
 * Renders Evidence.snippetHtml. This is the ONLY dangerouslySetInnerHTML in the app, and its input always
 * passes through sanitizeSnippetHtml, which escapes everything except bare <mark>/</mark>.
 */
export function SnippetHtml({ html, className }: { html: string; className?: string }) {
  return <span className={className} dangerouslySetInnerHTML={{ __html: sanitizeSnippetHtml(html) }} />;
}
