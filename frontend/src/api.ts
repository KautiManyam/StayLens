/**
 * Typed client for the StayLens backend. Types mirror the Java records exactly:
 *   backend/src/main/java/com/staylens/search/SearchApi.java (+ SearchMode.java)
 *   backend/src/main/java/com/staylens/ask/AskApi.java
 *   backend/src/main/java/com/staylens/listing/ListingApi.java
 *
 * Conventions: Java LocalDate -> ISO "YYYY-MM-DD" string; boxed Integer/Double/String -> `T | null`;
 * primitive long/int/double/boolean -> non-null. Listing and review ids are strings (Inside Airbnb ids exceed 2^53, beyond exact JS numbers).
 *
 * Set VITE_MOCK=1 (e.g. `npm run dev:mock`) to serve realistic sample data from src/mocks instead of
 * calling the network. The default build always calls the real API.
 */

/** ISO-8601 calendar date, "YYYY-MM-DD" (Java LocalDate). */
export type IsoDate = string;

/** Listing / review id. Serialised as a string by the backend: the ids exceed Number.MAX_SAFE_INTEGER. */
export type Id = string;

// ---------- search (SearchApi.java) ----------

/** SearchMode enum, serialised lower-case via @JsonValue. */
export type SearchMode = 'fts' | 'vector' | 'hybrid';
export const SEARCH_MODES: readonly SearchMode[] = ['hybrid', 'fts', 'vector'];

export interface Filters {
  maxPriceCents: number | null;
  minGuests: number | null;
  roomType: string | null;
  neighbourhood: string | null;
}

export interface SearchRequest {
  /** @NotBlank, max 500 chars */
  query: string;
  filters?: Filters | null;
  /** 1..50, server default 10 */
  limit?: number | null;
  /** server default "hybrid" */
  mode?: SearchMode | null;
}

/** snippetHtml is HTML-escaped review text whose only tags are <mark>...</mark>. Always sanitise before rendering. */
export interface Evidence {
  reviewId: Id;
  snippetHtml: string;
  date: IsoDate | null;
}

export interface ListingHit {
  listingId: Id;
  name: string;
  neighbourhood: string | null;
  roomType: string | null;
  priceCents: number | null;
  rating: number | null;
  reviewCount: number | null;
  pictureUrl: string | null;
  score: number;
  evidence: Evidence[];
}

export interface SearchResponse {
  query: string;
  mode: SearchMode;
  results: ListingHit[];
  latencyMs: number;
}

// ---------- ask / compare (AskApi.java) ----------

export interface AskRequest {
  question: string;
}

/** snippet is plain text (not HTML). */
export interface Citation {
  reviewId: Id;
  date: IsoDate | null;
  snippet: string;
}

export interface Claim {
  text: string;
  citations: Citation[];
}

export type AbstainReason =
  | 'no_relevant_reviews'
  | 'model_abstained'
  | 'no_supported_claims'
  | 'model_error';

export interface AskResponse {
  listingId: Id;
  listingName: string;
  question: string;
  /** null when abstained */
  answer: string | null;
  /** empty when abstained */
  claims: Claim[];
  abstained: boolean;
  /** null unless abstained; string kept open in case the backend adds reasons */
  abstainReason: AbstainReason | (string & {}) | null;
  latencyMs: number;
}

export interface CompareRequest {
  /** 2..3 ids */
  listingIds: Id[];
  question: string;
}

export interface CompareResponse {
  question: string;
  results: AskResponse[];
  latencyMs: number;
}

// ---------- listings (ListingApi.java) ----------

/** text is plain (redacted) text, not HTML. */
export interface Review {
  reviewId: Id;
  date: IsoDate | null;
  text: string;
}

export interface ListingDetail {
  id: Id;
  name: string;
  /** plain text */
  description: string | null;
  neighbourhood: string | null;
  roomType: string | null;
  priceCents: number | null;
  accommodates: number | null;
  bedrooms: number | null;
  rating: number | null;
  reviewCount: number | null;
  latitude: number | null;
  longitude: number | null;
  pictureUrl: string | null;
  amenities: string[];
  /** stored reviews, newest first */
  reviews: Review[];
}

export interface FilterOptions {
  neighbourhoods: string[];
  roomTypes: string[];
  maxPriceCents: number;
}

// ---------- errors ----------

/** Spring ProblemDetail (RFC 9457) body. */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
}

export class ApiError extends Error {
  readonly status: number;
  readonly problem: ProblemDetail | null;

  constructor(status: number, message: string, problem: ProblemDetail | null = null) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.problem = problem;
  }

  get isNotFound(): boolean {
    return this.status === 404;
  }
}

// ---------- transport ----------

export interface StayLensApi {
  search(req: SearchRequest, signal?: AbortSignal): Promise<SearchResponse>;
  ask(listingId: Id, req: AskRequest, signal?: AbortSignal): Promise<AskResponse>;
  compare(req: CompareRequest, signal?: AbortSignal): Promise<CompareResponse>;
  listing(id: Id, signal?: AbortSignal): Promise<ListingDetail>;
  filters(signal?: AbortSignal): Promise<FilterOptions>;
}

async function request<T>(method: 'GET' | 'POST', path: string, body?: unknown, signal?: AbortSignal): Promise<T> {
  let res: Response;
  try {
    res = await fetch(path, {
      method,
      signal,
      headers: body === undefined ? { accept: 'application/json' } : { accept: 'application/json', 'content-type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch (e) {
    if (e instanceof DOMException && e.name === 'AbortError') throw e;
    throw new ApiError(0, 'Could not reach the StayLens server. Is the backend running?');
  }

  if (!res.ok) {
    let problem: ProblemDetail | null = null;
    try {
      problem = (await res.json()) as ProblemDetail;
    } catch {
      /* non-JSON error body (e.g. proxy error page) */
    }
    const message =
      problem?.detail || problem?.title || (res.status === 404
        ? 'Not found'
        : res.status >= 500 && !problem
          ? `The StayLens server is unavailable (HTTP ${res.status}). Is the backend running?`
          : `Request failed (${res.status})`);
    throw new ApiError(res.status, message, problem);
  }
  return (await res.json()) as T;
}

const httpApi: StayLensApi = {
  search: (req, signal) => request<SearchResponse>('POST', '/api/search', req, signal),
  ask: (listingId, req, signal) =>
    request<AskResponse>('POST', `/api/listings/${encodeURIComponent(listingId)}/ask`, req, signal),
  compare: (req, signal) => request<CompareResponse>('POST', '/api/compare', req, signal),
  listing: (id, signal) => request<ListingDetail>('GET', `/api/listings/${encodeURIComponent(id)}`, undefined, signal),
  filters: (signal) => request<FilterOptions>('GET', '/api/filters', undefined, signal),
};

const useMock = import.meta.env.VITE_MOCK === '1';

let mockApi: Promise<StayLensApi> | null = null;
function getMock(): Promise<StayLensApi> {
  // Dynamic import keeps mock data out of the production bundle unless VITE_MOCK=1.
  mockApi ??= import('./mocks/mockApi').then((m) => m.mockApi);
  return mockApi;
}

export const isMockMode = useMock;

export const api: StayLensApi = useMock
  ? {
      search: async (req, signal) => (await getMock()).search(req, signal),
      ask: async (id, req, signal) => (await getMock()).ask(id, req, signal),
      compare: async (req, signal) => (await getMock()).compare(req, signal),
      listing: async (id, signal) => (await getMock()).listing(id, signal),
      filters: async (signal) => (await getMock()).filters(signal),
    }
  : httpApi;

// ---------- formatting helpers ----------

export function formatPrice(priceCents: number | null): string | null {
  if (priceCents == null) return null;
  const dollars = priceCents / 100;
  return dollars.toLocaleString('en-US', {
    style: 'currency',
    currency: 'USD',
    maximumFractionDigits: dollars % 1 === 0 ? 0 : 2,
  });
}

export function formatDate(date: IsoDate | null): string | null {
  if (!date) return null;
  const [y, m, d] = date.split('-').map(Number);
  if (!y || !m) return date;
  return new Date(Date.UTC(y, m - 1, d || 1)).toLocaleDateString('en-US', {
    month: 'short',
    year: 'numeric',
    timeZone: 'UTC',
  });
}

export function isAbortError(e: unknown): boolean {
  return e instanceof DOMException && e.name === 'AbortError';
}

export function errorMessage(e: unknown): string {
  if (e instanceof ApiError) return e.message;
  if (e instanceof Error) return e.message;
  return 'Something went wrong.';
}
