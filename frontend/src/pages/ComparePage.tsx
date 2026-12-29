import { useEffect, useId, useMemo, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import {
  ApiError,
  api,
  errorMessage,
  formatPrice,
  isAbortError,
  type AskResponse,
  type CompareResponse,
  type ListingDetail,
} from '../api';
import { AnswerView, formatLatency } from '../components/AnswerView';
import { ListingImage } from '../components/ListingImage';
import { QuestionForm } from '../components/QuestionForm';
import { Rating } from '../components/Rating';
import { ErrorState } from '../components/States';
import { useAsync } from '../lib/useAsync';
import styles from './ComparePage.module.css';

const SUGGESTED = ['Is it quiet at night?', 'How is the wifi for remote work?', 'Is it walkable to restaurants?', 'Is it good for kids?'];

/** Parse ?ids=1,2,3 → 2–3 unique numeric id strings (kept as strings: ids exceed 2^53), or null if invalid. */
export function parseIds(raw: string | null): string[] | null {
  if (!raw) return null;
  const parts = raw.split(',').map((s) => s.trim()).filter(Boolean);
  if (!parts.every((p) => /^\d+$/.test(p))) return null;
  const ids = [...new Set(parts.map((p) => p.replace(/^0+(?=\d)/, "")))];
  return ids.length >= 2 && ids.length <= 3 ? ids : null;
}

type Header = { status: 'loading' } | { status: 'ok'; listing: ListingDetail } | { status: 'error'; error: unknown };

type CompareState =
  | { status: 'idle' }
  | { status: 'loading'; question: string }
  | { status: 'success'; data: CompareResponse }
  | { status: 'error'; question: string; error: unknown };

export function ComparePage() {
  const [params] = useSearchParams();
  const ids = useMemo(() => parseIds(params.get('ids')), [params]);
  const uid = useId();

  useEffect(() => {
    document.title = 'Compare stays — StayLens';
  }, []);

  // Column headers (name, price, rating, photo) come from GET /api/listings/{id}.
  const headers = useAsync<Header[]>(ids ? ids.join(',') : null, (signal) =>
    Promise.all(
      ids!.map((id) =>
        api.listing(id, signal).then(
          (listing): Header => ({ status: 'ok', listing }),
          (error): Header => {
            if (isAbortError(error)) throw error;
            return { status: 'error', error };
          },
        ),
      ),
    ),
  );

  const [cmp, setCmp] = useState<CompareState>({ status: 'idle' });
  const abort = useRef<AbortController | null>(null);
  useEffect(() => {
    setCmp({ status: 'idle' });
    return () => abort.current?.abort();
  }, [ids]);

  if (!ids) {
    return (
      <div className="container">
        <div className={styles.invalid}>
          <h1 className={styles.title}>Pick 2 or 3 stays to compare</h1>
          <p className="muted">
            Tick “Compare” on search results, then open the compare tray. Links look like <code>/compare?ids=1,2</code>.
          </p>
          <Link to="/" className="btn">
            Go to search
          </Link>
        </div>
      </div>
    );
  }

  const run = (question: string) => {
    abort.current?.abort();
    const ctrl = new AbortController();
    abort.current = ctrl;
    setCmp({ status: 'loading', question });
    api.compare({ listingIds: ids, question }, ctrl.signal).then(
      (data) => !ctrl.signal.aborted && setCmp({ status: 'success', data }),
      (error) => !ctrl.signal.aborted && !isAbortError(error) && setCmp({ status: 'error', question, error }),
    );
  };

  const headerFor = (i: number): Header =>
    headers.status === 'success' ? headers.data[i] : headers.status === 'error' ? { status: 'error', error: headers.error } : { status: 'loading' };

  const answerFor = (id: string, i: number): AskResponse | undefined => {
    if (cmp.status !== 'success') return undefined;
    return cmp.data.results.find((r) => r.listingId === id) ?? cmp.data.results[i];
  };

  return (
    <div className="container">
      <Link to="/" className={styles.back}>
        ← Back to search
      </Link>
      <header className={styles.head}>
        <h1 className={styles.title}>Compare {ids.length} stays</h1>
        <p className="muted">One question, answered separately from each listing’s own reviews.</p>
      </header>

      <section className={`card ${styles.askCard}`} aria-label="Ask all listings">
        <QuestionForm
          label="Ask all of them"
          placeholder="e.g. Is it quiet at night?"
          suggestions={SUGGESTED}
          busy={cmp.status === 'loading'}
          onAsk={run}
          submitLabel="Compare"
        />
        {cmp.status === 'success' && (
          <p className={styles.meta}>
            “{cmp.data.question}” · answered in {formatLatency(cmp.data.latencyMs)}
          </p>
        )}
        {cmp.status === 'error' && (
          <ErrorState error={cmp.error} title="We couldn’t compare these" onRetry={() => run(cmp.question)} />
        )}
      </section>

      <div className={styles.grid} style={{ ['--cols' as string]: ids.length }} aria-live="polite" aria-busy={cmp.status === 'loading'}>
        {ids.map((id, i) => {
          const h = headerFor(i);
          const ans = answerFor(id, i);
          const name = h.status === 'ok' ? h.listing.name : ans?.listingName ?? `Listing ${id}`;
          return (
            <article key={id} className={`card ${styles.col}`} aria-labelledby={`${uid}-col-${id}`}>
              <ColumnHeader id={id} header={h} name={name} headingId={`${uid}-col-${id}`} />
              <div className={styles.answer}>
                {cmp.status === 'idle' && <p className={styles.placeholder}>Ask a question above to see what guests said here.</p>}
                {cmp.status === 'loading' && (
                  <div className={styles.skeleton} aria-hidden="true">
                    <div className="skeleton" style={{ height: 16, width: '90%' }} />
                    <div className="skeleton" style={{ height: 14, width: '75%' }} />
                    <div className="skeleton" style={{ height: 14, width: '82%' }} />
                    <div className="skeleton" style={{ height: 14, width: '50%' }} />
                  </div>
                )}
                {cmp.status === 'success' &&
                  (ans ? (
                    <AnswerView variant="inline" idPrefix={`${uid}-${id}`} response={ans} />
                  ) : (
                    <p className={styles.placeholder}>No answer came back for this listing.</p>
                  ))}
                {cmp.status === 'error' && <p className={styles.placeholder}>—</p>}
              </div>
            </article>
          );
        })}
      </div>
    </div>
  );
}

function ColumnHeader({ id, header, name, headingId }: { id: string; header: Header; name: string; headingId: string }) {
  if (header.status === 'loading') {
    return (
      <div className={styles.colHead} aria-hidden="true">
        <div className={`skeleton ${styles.thumb}`} />
        <div className="skeleton" style={{ height: 20, width: '80%' }} />
        <div className="skeleton" style={{ height: 14, width: '45%' }} />
      </div>
    );
  }
  if (header.status === 'error') {
    const notFound = header.error instanceof ApiError && header.error.isNotFound;
    return (
      <div className={styles.colHead}>
        <h2 id={headingId} className={styles.colName}>
          {name}
        </h2>
        <p className={styles.colError}>{notFound ? 'Listing not found.' : errorMessage(header.error)}</p>
      </div>
    );
  }
  const l = header.listing;
  const price = formatPrice(l.priceCents);
  return (
    <div className={styles.colHead}>
      <ListingImage src={l.pictureUrl} alt={l.name} className={styles.thumb} />
      <h2 id={headingId} className={styles.colName}>
        <Link to={`/listing/${id}`}>{l.name}</Link>
      </h2>
      <div className={styles.colFacts}>
        {price && (
          <span>
            <strong>{price}</strong> <span className="muted">/ night</span>
          </span>
        )}
        <Rating rating={l.rating} reviewCount={l.reviewCount} />
      </div>
    </div>
  );
}
