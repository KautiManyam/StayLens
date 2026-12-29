import {
  ApiError,
  type AskResponse,
  type Claim,
  type Evidence,
  type ListingDetail,
  type ListingHit,
  type Review,
  type StayLensApi,
} from '../api';
import { escapeHtml } from '../lib/sanitize';
import { MOCK_LISTINGS } from './data';

/**
 * In-browser fake of the StayLens backend (VITE_MOCK=1 only). Keyword matching stands in for hybrid search
 * and "answers" are stitched from matching reviews, but every response has the exact backend shape.
 *
 * Demo hooks: a search/question containing "error" returns a 500 ProblemDetail-style error; questions
 * with no matching review words abstain (no_relevant_reviews); unknown listing ids 404.
 */

const STOP = new Set(
  'a an and are at be by can do for from has have how i in is it its me my near of on or place stay that the there this to was what with you your'.split(
    ' ',
  ),
);

function terms(q: string): string[] {
  return [...new Set(q.toLowerCase().match(/[a-z0-9]+/g) ?? [])]
    .filter((t) => t.length > 2 && !STOP.has(t))
    .map((t) => (t.length > 4 && t.endsWith('s') ? t.slice(0, -1) : t));
}

function matches(text: string, ts: string[]): number {
  const lower = text.toLowerCase();
  return ts.reduce((n, t) => n + (lower.includes(t) ? 1 : 0), 0);
}

function highlight(text: string, ts: string[]): string {
  // Mirror the backend contract: escape the text, then wrap hits in <mark>.
  let html = escapeHtml(text);
  for (const t of ts) {
    html = html.replace(new RegExp(`(?<![&#])\\b(${t}[a-z]*)`, 'gi'), '<mark>$1</mark>');
  }
  return html;
}

function delay<T>(value: T, signal?: AbortSignal, ms = 350 + Math.random() * 400): Promise<T> {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => resolve(value), ms);
    signal?.addEventListener('abort', () => {
      clearTimeout(timer);
      reject(new DOMException('Aborted', 'AbortError'));
    });
  });
}

function problem(status: number, title: string, detail: string): ApiError {
  return new ApiError(status, detail, { type: 'about:blank', title, status, detail });
}

function find(id: number): ListingDetail {
  const l = MOCK_LISTINGS.find((x) => x.id === id);
  if (!l) throw problem(404, 'Not Found', `Listing ${id} not found`);
  return l;
}

function answerFor(listing: ListingDetail, question: string): AskResponse {
  const started = performance.now();
  const ts = terms(question);
  const relevant: Review[] = listing.reviews
    .map((r) => ({ r, n: matches(r.text, ts) }))
    .filter((x) => x.n > 0)
    .sort((a, b) => b.n - a.n)
    .map((x) => x.r)
    .slice(0, 4);

  const base = { listingId: listing.id, listingName: listing.name, question };
  const latencyMs = Math.round(performance.now() - started) + 600 + Math.round(Math.random() * 500);

  if (relevant.length === 0) {
    return { ...base, answer: null, claims: [], abstained: true, abstainReason: 'no_relevant_reviews', latencyMs };
  }

  const cite = (r: Review) => ({
    reviewId: r.reviewId,
    date: r.date,
    snippet: r.text.length > 160 ? `${r.text.slice(0, 157)}…` : r.text,
  });
  const claims: Claim[] = relevant.slice(0, 3).map((r, i) => ({
    text: `Guests ${i === 0 ? 'say' : 'also mention'}: ${r.text.split(/(?<=[.!?])\s/)[0].replace(/\.$/, '')}.`,
    citations: i === 0 && relevant[3] ? [cite(r), cite(relevant[3])] : [cite(r)],
  }));
  const answer =
    relevant.length > 1
      ? `Reviews of ${listing.name} speak to this directly; ${relevant.length} guests touch on it.`
      : `One review of ${listing.name} speaks to this.`;
  return { ...base, answer, claims, abstained: false, abstainReason: null, latencyMs };
}

export const mockApi: StayLensApi = {
  async search(req, signal) {
    const started = performance.now();
    if (/\berror\b/i.test(req.query)) {
      await delay(null, signal, 300);
      throw problem(500, 'Internal Server Error', 'Mock: simulated search failure.');
    }
    const ts = terms(req.query);
    const f = req.filters;
    const results: ListingHit[] = MOCK_LISTINGS.filter(
      (l) =>
        (f?.maxPriceCents == null || (l.priceCents ?? 0) <= f.maxPriceCents) &&
        (f?.minGuests == null || (l.accommodates ?? 0) >= f.minGuests) &&
        (!f?.roomType || l.roomType === f.roomType) &&
        (!f?.neighbourhood || l.neighbourhood === f.neighbourhood),
    )
      .map((l) => {
        const scored = l.reviews.map((r) => ({ r, n: matches(r.text, ts) })).filter((x) => x.n > 0);
        scored.sort((a, b) => b.n - a.n);
        const evidence: Evidence[] = scored.slice(0, 3).map(({ r }) => ({
          reviewId: r.reviewId,
          snippetHtml: highlight(r.text, ts),
          date: r.date,
        }));
        const score = scored.reduce((s, x) => s + x.n, 0) / 30 + (l.rating ?? 0) / 1000;
        return {
          listingId: l.id,
          name: l.name,
          neighbourhood: l.neighbourhood,
          roomType: l.roomType,
          priceCents: l.priceCents,
          rating: l.rating,
          reviewCount: l.reviewCount,
          pictureUrl: l.pictureUrl,
          score: Number(score.toFixed(4)),
          evidence,
        };
      })
      .filter((h) => h.evidence.length > 0)
      .sort((a, b) => b.score - a.score)
      .slice(0, req.limit ?? 10);
    const latencyMs = Math.round(performance.now() - started) + 40 + Math.round(Math.random() * 80);
    return delay({ query: req.query, mode: req.mode ?? 'hybrid', results, latencyMs }, signal);
  },

  async ask(listingId, req, signal) {
    if (/\berror\b/i.test(req.question)) {
      await delay(null, signal, 400);
      throw problem(502, 'Bad Gateway', 'Mock: the answer model is unavailable.');
    }
    const listing = find(listingId);
    return delay(answerFor(listing, req.question), signal, 900);
  },

  async compare(req, signal) {
    if (req.listingIds.length < 2 || req.listingIds.length > 3) {
      throw problem(400, 'Bad Request', 'listingIds: size must be between 2 and 3');
    }
    const results = req.listingIds.map((id) => answerFor(find(id), req.question));
    const latencyMs = Math.max(...results.map((r) => r.latencyMs)) + 50;
    return delay({ question: req.question, results, latencyMs }, signal, 1200);
  },

  async listing(id, signal) {
    await delay(null, signal, 250);
    return find(id);
  },

  async filters(signal) {
    const neighbourhoods = [...new Set(MOCK_LISTINGS.map((l) => l.neighbourhood).filter((n): n is string => !!n))].sort();
    const roomTypes = [...new Set(MOCK_LISTINGS.map((l) => l.roomType).filter((n): n is string => !!n))].sort();
    const maxPriceCents = Math.max(...MOCK_LISTINGS.map((l) => l.priceCents ?? 0));
    return delay({ neighbourhoods, roomTypes, maxPriceCents }, signal, 150);
  },
};
