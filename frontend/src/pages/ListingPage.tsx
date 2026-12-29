import { useEffect, useId, useMemo, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { ApiError, api, formatDate, formatPrice, isAbortError, type AskResponse, type ListingDetail } from '../api';
import { AnswerView, citationNumbers } from '../components/AnswerView';
import { ListingImage } from '../components/ListingImage';
import { QuestionForm } from '../components/QuestionForm';
import { Rating } from '../components/Rating';
import { ErrorState } from '../components/States';
import { compareHref, useCompare } from '../lib/compare';
import { useAsync } from '../lib/useAsync';
import { NotFoundPage } from './NotFoundPage';
import styles from './ListingPage.module.css';

export const SUGGESTED_QUESTIONS = [
  'Is it quiet at night?',
  'How fast is the wifi?',
  'Is it walkable to restaurants?',
  'Is parking easy?',
  'Is it good for kids?',
];

const INITIAL_REVIEWS = 8;
const INITIAL_AMENITIES = 14;

type AskState =
  | { status: 'idle' }
  | { status: 'loading'; question: string }
  | { status: 'success'; data: AskResponse }
  | { status: 'error'; question: string; error: unknown };

export function ListingPage() {
  const { id: rawId } = useParams();
  const id = rawId && /^\d+$/.test(rawId) ? Number(rawId) : null;
  const [retry, setRetry] = useState(0);
  const state = useAsync<ListingDetail>(id === null ? null : `${id}#${retry}`, (signal) => api.listing(id!, signal));

  if (id === null) return <NotFoundPage what="listing" />;
  if (state.status === 'error') {
    if (state.error instanceof ApiError && state.error.isNotFound) return <NotFoundPage what="listing" />;
    return (
      <div className="container">
        <BackLink />
        <ErrorState error={state.error} title="We couldn’t load this listing" onRetry={() => setRetry((r) => r + 1)} />
      </div>
    );
  }
  if (state.status !== 'success') return <ListingSkeleton />;
  return <ListingView key={state.data.id} listing={state.data} />;
}

function BackLink() {
  const navigate = useNavigate();
  const location = useLocation();
  const canGoBack = location.key !== 'default';
  return (
    <Link
      to="/"
      className={styles.back}
      onClick={(e) => {
        if (canGoBack) {
          e.preventDefault();
          navigate(-1);
        }
      }}
    >
      ← {canGoBack ? 'Back' : 'Search all stays'}
    </Link>
  );
}

function ListingView({ listing }: { listing: ListingDetail }) {
  const ids = useId();
  const compare = useCompare();
  const [descOpen, setDescOpen] = useState(false);
  const [allAmenities, setAllAmenities] = useState(false);
  const [showAllReviews, setShowAllReviews] = useState(false);
  const [ask, setAsk] = useState<AskState>({ status: 'idle' });
  const [active, setActive] = useState<{ reviewId: number; nonce: number } | null>(null);
  const askAbort = useRef<AbortController | null>(null);

  useEffect(() => {
    document.title = `${listing.name} — StayLens`;
  }, [listing.name]);
  useEffect(() => () => askAbort.current?.abort(), []);

  const price = formatPrice(listing.priceCents);
  const inCompare = compare.has(listing.id);
  const answer = ask.status === 'success' ? ask.data : null;
  const nums = useMemo(() => (answer ? citationNumbers(answer) : new Map<number, number>()), [answer]);

  const activeIndex = active ? listing.reviews.findIndex((r) => r.reviewId === active.reviewId) : -1;
  const reviewsShown =
    showAllReviews || activeIndex >= INITIAL_REVIEWS ? listing.reviews : listing.reviews.slice(0, INITIAL_REVIEWS);

  // Citation chip → scroll to the review, highlight it and move focus there (keyboard users land on it too).
  useEffect(() => {
    if (!active) return;
    const el = document.getElementById(`${ids}-review-${active.reviewId}`);
    if (!el) return;
    const reduce = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    el.scrollIntoView({ behavior: reduce ? 'auto' : 'smooth', block: 'center' });
    el.focus({ preventScroll: true });
  }, [active, ids]);

  const runAsk = (question: string) => {
    askAbort.current?.abort();
    const ctrl = new AbortController();
    askAbort.current = ctrl;
    setActive(null);
    setAsk({ status: 'loading', question });
    api.ask(listing.id, { question }, ctrl.signal).then(
      (data) => !ctrl.signal.aborted && setAsk({ status: 'success', data }),
      (error) => !ctrl.signal.aborted && !isAbortError(error) && setAsk({ status: 'error', question, error }),
    );
  };

  const facts = [
    listing.roomType,
    listing.accommodates != null ? `${listing.accommodates} ${listing.accommodates === 1 ? 'guest' : 'guests'}` : null,
    listing.bedrooms != null ? `${trimNum(listing.bedrooms)} ${listing.bedrooms === 1 ? 'bedroom' : 'bedrooms'}` : null,
    listing.neighbourhood ? `Neighbourhood ${listing.neighbourhood}` : null,
  ].filter((x): x is string => !!x);

  const amenities = allAmenities ? listing.amenities : listing.amenities.slice(0, INITIAL_AMENITIES);
  const descLong = (listing.description?.length ?? 0) > 360;

  return (
    <div className="container">
      <BackLink />

      <section className={styles.top} aria-labelledby={`${ids}-name`}>
        <ListingImage src={listing.pictureUrl} alt={listing.name} className={styles.photo} eager />
        <div className={`card ${styles.summary}`}>
          {listing.roomType && <p className={styles.kicker}>{listing.roomType}</p>}
          <h1 id={`${ids}-name`} className={styles.name}>
            {listing.name}
          </h1>
          <Rating rating={listing.rating} reviewCount={listing.reviewCount} />
          <p className={styles.price}>
            {price ? (
              <>
                <strong>{price}</strong> <span className="muted">/ night</span>
              </>
            ) : (
              <span className="muted">Price not listed</span>
            )}
          </p>
          <ul className={styles.facts}>
            {facts.map((f) => (
              <li key={f}>{f}</li>
            ))}
          </ul>
          <div className={styles.summaryActions}>
            <button
              type="button"
              className={`btn ${inCompare ? '' : 'btn-ghost'}`}
              aria-pressed={inCompare}
              disabled={!inCompare && compare.isFull}
              onClick={() => compare.toggle({ id: listing.id, name: listing.name })}
            >
              {inCompare ? '✓ In compare' : 'Add to compare'}
            </button>
            {inCompare && compare.items.length >= 2 && (
              <Link to={compareHref(compare.items.map((i) => i.id))} className={styles.compareLink}>
                Compare {compare.items.length} →
              </Link>
            )}
          </div>
        </div>
      </section>

      <div className={styles.columns}>
        <div className={styles.mainCol}>
          <section className={`card ${styles.askCard}`} aria-labelledby={`${ids}-ask`}>
            <div className={styles.askHead}>
              <h2 id={`${ids}-ask`} className={styles.h2}>
                Ask the reviews
              </h2>
              <p className="muted">
                Answers come only from this listing’s guest reviews, and every claim cites them. If guests didn’t
                mention it, StayLens says so.
              </p>
            </div>
            <QuestionForm
              label="Your question"
              placeholder="e.g. Is the street noisy at night?"
              suggestions={SUGGESTED_QUESTIONS}
              busy={ask.status === 'loading'}
              onAsk={runAsk}
            />
            <div className={styles.answerArea} aria-live="polite" aria-busy={ask.status === 'loading'}>
              {ask.status === 'loading' && <AnswerSkeleton question={ask.question} />}
              {ask.status === 'error' && (
                <ErrorState error={ask.error} title="We couldn’t get an answer" onRetry={() => runAsk(ask.question)} />
              )}
              {ask.status === 'success' && (
                <>
                  <p className={styles.askedQ}>
                    <span className="muted">You asked:</span> {ask.data.question}
                  </p>
                  <AnswerView
                    variant="scroll"
                    idPrefix={ids}
                    response={ask.data}
                    activeReviewId={active?.reviewId ?? null}
                    onCite={(reviewId) => setActive({ reviewId, nonce: Date.now() })}
                  />
                </>
              )}
            </div>
          </section>

          <section className={styles.reviews} aria-labelledby={`${ids}-reviews`}>
            <h2 id={`${ids}-reviews`} className={styles.h2}>
              Guest reviews <span className={styles.countBadge}>{listing.reviews.length}</span>
            </h2>
            {listing.reviews.length === 0 ? (
              <p className="muted">No reviews stored for this listing yet.</p>
            ) : (
              <ol className={styles.reviewList}>
                {reviewsShown.map((r) => {
                  const n = nums.get(r.reviewId);
                  const isActive = active?.reviewId === r.reviewId;
                  return (
                    <li key={r.reviewId}>
                      <article
                        id={`${ids}-review-${r.reviewId}`}
                        tabIndex={-1}
                        className={`${styles.review} ${n ? styles.cited : ''} ${isActive ? styles.active : ''}`}
                        aria-label={`Review${n ? ` [${n}]` : ''}${r.date ? ` from ${formatDate(r.date)}` : ''}`}
                        // remount on each chip click so the highlight animation replays
                        key={isActive ? `a${active?.nonce}` : 'n'}
                      >
                        <header className={styles.reviewHead}>
                          {n && <span className={styles.citeBadge}>[{n}]</span>}
                          {r.date && (
                            <time dateTime={r.date} className="muted">
                              {formatDate(r.date)}
                            </time>
                          )}
                        </header>
                        {/* plain text — never HTML */}
                        <p className={styles.reviewText}>{r.text}</p>
                      </article>
                    </li>
                  );
                })}
              </ol>
            )}
            {listing.reviews.length > reviewsShown.length && (
              <button type="button" className="btn btn-ghost" onClick={() => setShowAllReviews(true)}>
                Show all {listing.reviews.length} reviews
              </button>
            )}
          </section>
        </div>

        <aside className={styles.sideCol}>
          {listing.description && (
            <section className={styles.sideSection} aria-labelledby={`${ids}-about`}>
              <h2 id={`${ids}-about`} className={styles.h3}>
                About this stay
              </h2>
              <div id={`${ids}-desc`} className={`${styles.desc} ${descLong && !descOpen ? styles.descClamped : ''}`}>
                {listing.description.split(/\n{2,}/).map((para, i) => (
                  <p key={i}>{para}</p>
                ))}
              </div>
              {descLong && (
                <button
                  type="button"
                  className={styles.linkBtn}
                  aria-expanded={descOpen}
                  aria-controls={`${ids}-desc`}
                  onClick={() => setDescOpen((o) => !o)}
                >
                  {descOpen ? 'Show less' : 'Read more'}
                </button>
              )}
            </section>
          )}

          {listing.amenities.length > 0 && (
            <section className={styles.sideSection} aria-labelledby={`${ids}-amen`}>
              <h2 id={`${ids}-amen`} className={styles.h3}>
                Amenities
              </h2>
              <ul className={styles.chips}>
                {amenities.map((a) => (
                  <li key={a} className={styles.chip}>
                    {a}
                  </li>
                ))}
              </ul>
              {listing.amenities.length > INITIAL_AMENITIES && (
                <button type="button" className={styles.linkBtn} onClick={() => setAllAmenities((o) => !o)}>
                  {allAmenities ? 'Show fewer' : `Show all ${listing.amenities.length}`}
                </button>
              )}
            </section>
          )}
        </aside>
      </div>
    </div>
  );
}

function trimNum(n: number): string {
  return Number.isInteger(n) ? String(n) : n.toFixed(1);
}

function AnswerSkeleton({ question }: { question: string }) {
  return (
    <div className={styles.answerSkeleton}>
      <p className={styles.askedQ}>
        <span className="muted">Reading reviews for:</span> {question}
      </p>
      <div className="skeleton" style={{ height: 18, width: '85%' }} />
      <div className="skeleton" style={{ height: 14, width: '70%' }} />
      <div className="skeleton" style={{ height: 14, width: '78%' }} />
      <div className="skeleton" style={{ height: 14, width: '55%' }} />
    </div>
  );
}

function ListingSkeleton() {
  return (
    <div className="container" aria-busy="true" aria-label="Loading listing">
      <div className={styles.back} aria-hidden="true">
        &nbsp;
      </div>
      <div className={styles.top} aria-hidden="true">
        <div className={`skeleton ${styles.photo}`} style={{ aspectRatio: '3 / 2' }} />
        <div className={`card ${styles.summary}`}>
          <div className="skeleton" style={{ height: 12, width: '35%' }} />
          <div className="skeleton" style={{ height: 30, width: '90%' }} />
          <div className="skeleton" style={{ height: 30, width: '60%' }} />
          <div className="skeleton" style={{ height: 16, width: '40%' }} />
          <div className="skeleton" style={{ height: 16, width: '70%' }} />
        </div>
      </div>
    </div>
  );
}
