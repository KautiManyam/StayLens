import { useEffect, useId, useMemo, useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  SEARCH_MODES,
  api,
  formatPrice,
  type FilterOptions,
  type Filters,
  type SearchMode,
  type SearchRequest,
  type SearchResponse,
} from '../api';
import { ListingCard, ListingCardSkeleton } from '../components/ListingCard';
import { EmptyState, ErrorState } from '../components/States';
import { formatLatency } from '../components/AnswerView';
import { MAX_COMPARE, useCompare } from '../lib/compare';
import { useAsync } from '../lib/useAsync';
import styles from './SearchPage.module.css';

const EXAMPLES = [
  'quiet place with fast wifi for remote work',
  'walkable to downtown restaurants',
  'hot tub with mountain views',
  'good for a family with a dog',
];

const MODE_LABEL: Record<SearchMode, string> = { hybrid: 'Hybrid', fts: 'Keyword', vector: 'Semantic' };
const MODE_HINT: Record<SearchMode, string> = {
  hybrid: 'Keyword + semantic, merged with reciprocal rank fusion',
  fts: 'Postgres full-text search only',
  vector: 'Embedding similarity only',
};

const PRICE_STEPS_DOLLARS = [75, 100, 150, 200, 300, 500, 750];
const GUEST_OPTIONS = [1, 2, 3, 4, 6, 8, 10, 12];

/** URL is the source of truth for the current search, so back/forward restores results. */
interface UrlState {
  q: string;
  mode: SearchMode;
  maxPrice: string; // whole dollars
  guests: string;
  room: string;
  hood: string;
}

function readUrl(p: URLSearchParams): UrlState {
  const mode = p.get('mode');
  return {
    q: p.get('q') ?? '',
    mode: (SEARCH_MODES as readonly string[]).includes(mode ?? '') ? (mode as SearchMode) : 'hybrid',
    maxPrice: p.get('maxPrice') ?? '',
    guests: p.get('guests') ?? '',
    room: p.get('room') ?? '',
    hood: p.get('hood') ?? '',
  };
}

function writeUrl(s: UrlState): URLSearchParams {
  const p = new URLSearchParams();
  if (s.q.trim()) p.set('q', s.q.trim());
  if (s.mode !== 'hybrid') p.set('mode', s.mode);
  if (s.maxPrice) p.set('maxPrice', s.maxPrice);
  if (s.guests) p.set('guests', s.guests);
  if (s.room) p.set('room', s.room);
  if (s.hood) p.set('hood', s.hood);
  return p;
}

function toRequest(s: UrlState): SearchRequest {
  const int = (v: string) => (/^\d+$/.test(v) ? Number(v) : null);
  const dollars = int(s.maxPrice);
  const filters: Filters = {
    maxPriceCents: dollars == null ? null : dollars * 100,
    minGuests: int(s.guests) || null,
    roomType: s.room || null,
    neighbourhood: s.hood || null,
  };
  return { query: s.q.trim(), filters, limit: 12, mode: s.mode };
}

// Results for URLs already visited this session: back-navigation is instant and doesn't re-hit the API.
const resultCache = new Map<string, SearchResponse>();

export function SearchPage() {
  const [params, setParams] = useSearchParams();
  const urlState = useMemo(() => readUrl(params), [params]);
  const key = urlState.q.trim() ? writeUrl(urlState).toString() : null;
  const [form, setForm] = useState<UrlState>(urlState);
  const [retry, setRetry] = useState(0);
  const ids = useId();
  const compare = useCompare();

  // keep the form in sync when the URL changes (back/forward, example clicks)
  useEffect(() => setForm(urlState), [urlState]);

  const filterOptions = useAsync<FilterOptions>('filters', (signal) => api.filters(signal));
  const cached = key ? resultCache.get(key) : undefined;
  const search = useAsync<SearchResponse>(cached || !key ? null : `${key}#${retry}`, async (signal) => {
    const res = await api.search(toRequest(urlState), signal);
    resultCache.set(key!, res);
    return res;
  });
  const result: SearchResponse | undefined = cached ?? (search.status === 'success' ? search.data : undefined);

  useEffect(() => {
    document.title = urlState.q ? `${urlState.q} — StayLens` : 'StayLens — search stays by what guests said';
  }, [urlState.q]);

  const submit = (next: UrlState) => {
    if (!next.q.trim()) return;
    const p = writeUrl(next);
    if (p.toString() === params.toString()) {
      // same search again: refresh it
      resultCache.delete(p.toString());
      setRetry((r) => r + 1);
    } else {
      setParams(p);
    }
  };

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    submit(form);
  };

  const update = <K extends keyof UrlState>(k: K, v: UrlState[K]) => setForm((f) => ({ ...f, [k]: v }));

  // Filter changes re-run the current search right away (if there is one); the query itself waits for Enter.
  const updateFilter = <K extends keyof UrlState>(k: K, v: UrlState[K]) => {
    const next = { ...form, [k]: v };
    setForm(next);
    if (urlState.q.trim()) submit(next);
  };

  const opts = filterOptions.status === 'success' ? filterOptions.data : null;
  const priceSteps = useMemo(() => {
    const maxDollars = opts ? Math.ceil(opts.maxPriceCents / 100) : Infinity;
    return PRICE_STEPS_DOLLARS.filter((d) => d < maxDollars);
  }, [opts]);

  const hasQuery = !!urlState.q.trim();
  const activeFilters = [urlState.maxPrice, urlState.guests, urlState.room, urlState.hood].filter(Boolean).length;

  return (
    <div className="container">
      <section className={`${styles.hero} ${hasQuery ? styles.heroCompact : ''}`} aria-labelledby={`${ids}-title`}>
        {!hasQuery && (
          <>
            <p className={styles.eyebrow}>~300 Asheville stays · ~12,000 guest reviews</p>
            <h1 id={`${ids}-title`} className={styles.title}>
              Find a stay by what guests actually said.
            </h1>
            <p className={styles.lede}>
              Ask in plain English. StayLens searches every review and shows you the lines that matched.
            </p>
          </>
        )}
        {hasQuery && (
          <h1 id={`${ids}-title`} className="visually-hidden">
            Search stays
          </h1>
        )}

        <form className={styles.form} onSubmit={onSubmit} role="search" aria-label="Search listings by reviews">
          <div className={styles.searchRow}>
            <label htmlFor={`${ids}-q`} className="visually-hidden">
              What matters to you?
            </label>
            <svg className={styles.searchIcon} viewBox="0 0 24 24" aria-hidden="true">
              <circle cx="10.5" cy="10.5" r="6.5" fill="none" stroke="currentColor" strokeWidth="2" />
              <path d="M15.5 15.5L21 21" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
            </svg>
            <input
              id={`${ids}-q`}
              className={styles.searchInput}
              type="search"
              name="q"
              value={form.q}
              maxLength={500}
              placeholder="e.g. quiet place with fast wifi, walkable to restaurants"
              onChange={(e) => update('q', e.target.value)}
              autoFocus={!hasQuery}
              autoComplete="off"
              enterKeyHint="search"
            />
            <button type="submit" className={`btn ${styles.searchBtn}`} disabled={!form.q.trim()}>
              Search
            </button>
          </div>

          <fieldset className={styles.filters}>
            <legend className="visually-hidden">Filters</legend>

            <div className={styles.field}>
              <label htmlFor={`${ids}-price`}>Max price</label>
              <select id={`${ids}-price`} value={form.maxPrice} onChange={(e) => updateFilter('maxPrice', e.target.value)}>
                <option value="">Any price</option>
                {priceSteps.map((d) => (
                  <option key={d} value={String(d)}>
                    {formatPrice(d * 100)} / night
                  </option>
                ))}
                {form.maxPrice && !priceSteps.includes(Number(form.maxPrice)) && (
                  <option value={form.maxPrice}>{formatPrice(Number(form.maxPrice) * 100) ?? form.maxPrice} / night</option>
                )}
              </select>
            </div>

            <div className={styles.field}>
              <label htmlFor={`${ids}-guests`}>Guests</label>
              <select id={`${ids}-guests`} value={form.guests} onChange={(e) => updateFilter('guests', e.target.value)}>
                <option value="">Any</option>
                {GUEST_OPTIONS.map((g) => (
                  <option key={g} value={String(g)}>
                    {g}+ {g === 1 ? 'guest' : 'guests'}
                  </option>
                ))}
              </select>
            </div>

            <div className={styles.field}>
              <label htmlFor={`${ids}-room`}>Room type</label>
              <select id={`${ids}-room`} value={form.room} onChange={(e) => updateFilter('room', e.target.value)}>
                <option value="">Any type</option>
                {withCurrent(opts?.roomTypes, form.room).map((r) => (
                  <option key={r} value={r}>
                    {r}
                  </option>
                ))}
              </select>
            </div>

            <div className={styles.field}>
              <label htmlFor={`${ids}-hood`}>Neighbourhood</label>
              <select id={`${ids}-hood`} value={form.hood} onChange={(e) => updateFilter('hood', e.target.value)}>
                <option value="">All of Asheville</option>
                {withCurrent(opts?.neighbourhoods, form.hood).map((n) => (
                  <option key={n} value={n}>
                    {n}
                  </option>
                ))}
              </select>
            </div>

            <div className={styles.modeField} role="radiogroup" aria-label="Search mode">
              <span className={styles.modeLabel} aria-hidden="true">
                Mode
              </span>
              <div className={styles.segmented}>
                {SEARCH_MODES.map((m) => (
                  <label key={m} className={styles.segment} title={MODE_HINT[m]}>
                    <input
                      type="radio"
                      name="mode"
                      value={m}
                      checked={form.mode === m}
                      onChange={() => updateFilter('mode', m)}
                    />
                    <span>{MODE_LABEL[m]}</span>
                  </label>
                ))}
              </div>
            </div>
          </fieldset>
          {filterOptions.status === 'error' && (
            <p className={styles.filterNote} role="status">
              Couldn’t load room types and neighbourhoods; search still works.
            </p>
          )}
        </form>

        {!hasQuery && (
          <div className={styles.examples}>
            <span className="muted">Try:</span>
            {EXAMPLES.map((ex) => (
              <button key={ex} type="button" className={styles.example} onClick={() => submit({ ...form, q: ex })}>
                {ex}
              </button>
            ))}
          </div>
        )}
      </section>

      {hasQuery && (
        <section aria-labelledby={`${ids}-results`} aria-busy={!result && search.status === 'loading'} className={styles.results}>
          <div className={styles.resultsHead}>
            <h2 id={`${ids}-results`} className={styles.resultsTitle} aria-live="polite">
              {result
                ? `${result.results.length} ${result.results.length === 1 ? 'stay' : 'stays'} for “${result.query}”`
                : search.status === 'error'
                  ? 'Search failed'
                  : 'Searching reviews…'}
            </h2>
            {result && (
              <p className={styles.resultsMeta}>
                {MODE_LABEL[result.mode] ?? result.mode} search · {formatLatency(result.latencyMs)}
                {activeFilters > 0 && ` · ${activeFilters} ${activeFilters === 1 ? 'filter' : 'filters'}`}
              </p>
            )}
          </div>

          <p id="compare-limit" className="visually-hidden">
            You can compare up to {MAX_COMPARE} listings. Remove one to add another.
          </p>
          {compare.items.length === 0 && result && result.results.length > 1 && (
            <p className={styles.compareHint}>Tick “Compare” on 2–3 stays to ask them the same question side by side.</p>
          )}

          {result ? (
            result.results.length === 0 ? (
              <EmptyState title="No listings matched — try fewer filters">
                <p>Or rephrase the question the way a guest might describe it.</p>
              </EmptyState>
            ) : (
              <ol className={styles.list}>
                {result.results.map((hit, i) => (
                  <li key={hit.listingId}>
                    <ListingCard hit={hit} rank={i} />
                  </li>
                ))}
              </ol>
            )
          ) : search.status === 'error' ? (
            <ErrorState error={search.error} title="We couldn’t run that search" onRetry={() => setRetry((r) => r + 1)} />
          ) : (
            <div className={styles.list} aria-hidden="true">
              {[0, 1, 2].map((i) => (
                <ListingCardSkeleton key={i} />
              ))}
            </div>
          )}
        </section>
      )}
    </div>
  );
}

/** Keep a URL-provided value selectable even if /api/filters hasn't loaded (or doesn't list it). */
function withCurrent(list: string[] | undefined, current: string): string[] {
  const l = list ?? [];
  return current && !l.includes(current) ? [current, ...l] : l;
}
