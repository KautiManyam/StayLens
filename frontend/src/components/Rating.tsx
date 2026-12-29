import styles from './Rating.module.css';

export function Rating({ rating, reviewCount }: { rating: number | null; reviewCount: number | null }) {
  const count = reviewCount ?? 0;
  if (rating == null) {
    return <span className={styles.rating}>{count > 0 ? `${count} reviews` : 'No rating yet'}</span>;
  }
  return (
    <span className={styles.rating} aria-label={`Rated ${rating.toFixed(2)} out of 5 from ${count} reviews`}>
      <svg viewBox="0 0 20 20" className={styles.star} aria-hidden="true">
        <path d="M10 1.8l2.5 5.3 5.8.7-4.3 4 1.1 5.8L10 14.8l-5.1 2.8 1.1-5.8-4.3-4 5.8-.7z" fill="currentColor" />
      </svg>
      <strong>{rating.toFixed(2)}</strong>
      <span className={styles.count}>({count.toLocaleString('en-US')})</span>
    </span>
  );
}
