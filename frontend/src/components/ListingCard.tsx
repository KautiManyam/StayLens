import { Link } from 'react-router-dom';
import { formatDate, formatPrice, type ListingHit } from '../api';
import { useCompare } from '../lib/compare';
import { ListingImage } from './ListingImage';
import { Rating } from './Rating';
import { SnippetHtml } from './SnippetHtml';
import styles from './ListingCard.module.css';

export function ListingCard({ hit, rank }: { hit: ListingHit; rank: number }) {
  const compare = useCompare();
  const checked = compare.has(hit.listingId);
  const disabled = !checked && compare.isFull;
  const price = formatPrice(hit.priceCents);
  const href = `/listing/${hit.listingId}`;
  const checkboxId = `compare-${hit.listingId}`;
  const meta = [hit.roomType, hit.neighbourhood].filter(Boolean).join(' · ');

  return (
    <article className={`card ${styles.card} ${checked ? styles.selected : ''}`} aria-labelledby={`hit-${hit.listingId}`}>
      <Link to={href} className={styles.photoLink} tabIndex={-1} aria-hidden="true">
        <ListingImage src={hit.pictureUrl} alt={hit.name} className={styles.photo} eager={rank < 2} />
      </Link>

      <div className={styles.body}>
        <header className={styles.head}>
          <div className={styles.titleBlock}>
            {meta && <p className={styles.meta}>{meta}</p>}
            <h3 className={styles.name} id={`hit-${hit.listingId}`}>
              <Link to={href}>{hit.name}</Link>
            </h3>
          </div>
          <div className={styles.priceBlock}>
            {price ? (
              <p className={styles.price}>
                <strong>{price}</strong>
                <span className="muted"> / night</span>
              </p>
            ) : (
              <p className="muted">Price n/a</p>
            )}
            <Rating rating={hit.rating} reviewCount={hit.reviewCount} />
          </div>
        </header>

        {hit.evidence.length > 0 && (
          <div className={styles.evidence}>
            <p className={styles.evidenceLabel}>What guests said</p>
            <ul>
              {hit.evidence.slice(0, 3).map((ev) => (
                <li key={ev.reviewId} className={styles.snippet}>
                  <SnippetHtml html={ev.snippetHtml} />
                  {ev.date && (
                    <time className={styles.date} dateTime={ev.date}>
                      {formatDate(ev.date)}
                    </time>
                  )}
                </li>
              ))}
            </ul>
          </div>
        )}

        <footer className={styles.foot}>
          <label className={`${styles.compare} ${disabled ? styles.compareDisabled : ''}`} htmlFor={checkboxId}>
            <input
              id={checkboxId}
              type="checkbox"
              checked={checked}
              disabled={disabled}
              onChange={() => compare.toggle({ id: hit.listingId, name: hit.name })}
              aria-describedby={disabled ? 'compare-limit' : undefined}
            />
            <span>{checked ? 'Added to compare' : 'Compare'}</span>
          </label>
          <Link to={href} className={styles.ask}>
            Ask the reviews →
          </Link>
        </footer>
      </div>
    </article>
  );
}

export function ListingCardSkeleton() {
  return (
    <div className={`card ${styles.card}`} aria-hidden="true">
      <div className={`skeleton ${styles.photo} ${styles.photoSkeleton}`} />
      <div className={styles.body}>
        <div className="skeleton" style={{ height: 12, width: '30%' }} />
        <div className="skeleton" style={{ height: 22, width: '70%', marginTop: 8 }} />
        <div className="skeleton" style={{ height: 14, width: '95%', marginTop: 20 }} />
        <div className="skeleton" style={{ height: 14, width: '88%', marginTop: 10 }} />
        <div className="skeleton" style={{ height: 14, width: '60%', marginTop: 10 }} />
      </div>
    </div>
  );
}
