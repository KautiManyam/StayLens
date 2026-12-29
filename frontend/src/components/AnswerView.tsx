import { Fragment, useMemo, useState } from 'react';
import { formatDate, type AskResponse, type Citation } from '../api';
import styles from './AnswerView.module.css';

export const ABSTAIN_MESSAGE = "The reviews don't say. Try asking about something guests would mention.";

/** Stable [1], [2], … numbering per distinct cited review, in order of first appearance. */
export function citationNumbers(res: AskResponse): Map<string, number> {
  const nums = new Map<string, number>();
  for (const claim of res.claims) {
    for (const c of claim.citations) if (!nums.has(c.reviewId)) nums.set(c.reviewId, nums.size + 1);
  }
  return nums;
}

type Props =
  | {
      response: AskResponse;
      /** Listing page: chip jumps to the review in the list below. */
      variant: 'scroll';
      onCite: (reviewId: string) => void;
      activeReviewId?: string | null;
      idPrefix: string;
    }
  | {
      response: AskResponse;
      /** Compare page: chip toggles the cited snippet inline. */
      variant: 'inline';
      idPrefix: string;
    };

export function AnswerView(props: Props) {
  const { response, idPrefix } = props;
  const nums = useMemo(() => citationNumbers(response), [response]);
  const [open, setOpen] = useState<Set<string>>(() => new Set());

  if (response.abstained) {
    return (
      <div className={styles.abstain} role="status">
        <svg viewBox="0 0 24 24" className={styles.abstainIcon} aria-hidden="true">
          <circle cx="12" cy="12" r="10" fill="none" stroke="currentColor" strokeWidth="2" />
          <path d="M12 7v6M12 16.5v.5" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" />
        </svg>
        <div>
          <p className={styles.abstainText}>{ABSTAIN_MESSAGE}</p>
          {response.abstainReason === 'model_error' && (
            <p className={styles.abstainNote}>The answer service had a problem, so StayLens did not guess.</p>
          )}
        </div>
      </div>
    );
  }

  const toggle = (key: string) =>
    setOpen((cur) => {
      const next = new Set(cur);
      if (next.has(key)) next.delete(key);
      else next.add(key);
      return next;
    });

  return (
    <div className={styles.answer}>
      {response.answer && <p className={styles.summary}>{response.answer}</p>}
      {response.claims.length > 0 && (
        <ul className={styles.claims}>
          {response.claims.map((claim, ci) => {
            const expanded =
              props.variant === 'inline' ? claim.citations.filter((c) => open.has(`${ci}:${c.reviewId}`)) : [];
            return (
              <li key={ci} className={styles.claim}>
                <span className={styles.claimText}>{claim.text}</span>{' '}
                <span className={styles.chips}>
                  {claim.citations.map((c) => {
                    const n = nums.get(c.reviewId)!;
                    const date = formatDate(c.date);
                    const label = `Citation ${n}: review${date ? ` from ${date}` : ''}`;
                    if (props.variant === 'scroll') {
                      return (
                        <button
                          key={c.reviewId}
                          type="button"
                          className={`${styles.chip} ${props.activeReviewId === c.reviewId ? styles.chipActive : ''}`}
                          onClick={() => props.onCite(c.reviewId)}
                          aria-label={`${label}. Jump to review`}
                          title={c.snippet}
                        >
                          {n}
                        </button>
                      );
                    }
                    const key = `${ci}:${c.reviewId}`;
                    const isOpen = open.has(key);
                    return (
                      <button
                        key={c.reviewId}
                        type="button"
                        className={`${styles.chip} ${isOpen ? styles.chipActive : ''}`}
                        onClick={() => toggle(key)}
                        aria-expanded={isOpen}
                        aria-controls={`${idPrefix}-cite-${key}`}
                        aria-label={`${label}. ${isOpen ? 'Hide' : 'Show'} snippet`}
                      >
                        {n}
                      </button>
                    );
                  })}
                </span>
                {expanded.length > 0 && (
                  <div className={styles.snippets}>
                    {expanded.map((c) => (
                      <Fragment key={c.reviewId}>
                        <CitedSnippet id={`${idPrefix}-cite-${ci}:${c.reviewId}`} n={nums.get(c.reviewId)!} citation={c} />
                      </Fragment>
                    ))}
                  </div>
                )}
              </li>
            );
          })}
        </ul>
      )}
      <p className={styles.latency}>
        {response.claims.length} {response.claims.length === 1 ? 'claim' : 'claims'}, {nums.size} cited{' '}
        {nums.size === 1 ? 'review' : 'reviews'} · answered in {formatLatency(response.latencyMs)}
      </p>
    </div>
  );
}

function CitedSnippet({ id, n, citation }: { id: string; n: number; citation: Citation }) {
  const date = formatDate(citation.date);
  return (
    <blockquote id={id} className={styles.snippet}>
      <span className={styles.snippetNum} aria-hidden="true">
        [{n}]
      </span>
      {/* plain text — never HTML */}
      <span>“{citation.snippet}”</span>
      {date && <span className={styles.snippetDate}> — {date}</span>}
    </blockquote>
  );
}

export function formatLatency(ms: number): string {
  return ms < 1000 ? `${ms} ms` : `${(ms / 1000).toFixed(1)} s`;
}
