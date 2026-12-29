import { useEffect } from 'react';
import { Link } from 'react-router-dom';
import styles from './NotFoundPage.module.css';

export function NotFoundPage({ what = 'page' }: { what?: 'page' | 'listing' }) {
  useEffect(() => {
    document.title = 'Not found — StayLens';
  }, []);
  return (
    <div className={`container ${styles.wrap}`}>
      <p className={styles.code}>404</p>
      <h1 className={styles.title}>{what === 'listing' ? 'We couldn’t find that listing' : 'This page wandered off'}</h1>
      <p className="muted">
        {what === 'listing'
          ? 'It may have been removed from the dataset, or the link is mistyped.'
          : 'The address doesn’t match anything in StayLens.'}
      </p>
      <Link to="/" className="btn">
        Back to search
      </Link>
    </div>
  );
}
