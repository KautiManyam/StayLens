import type { ReactNode } from 'react';
import { errorMessage } from '../api';
import styles from './States.module.css';

export function ErrorState({ error, title = 'Something went wrong', onRetry }: { error: unknown; title?: string; onRetry?: () => void }) {
  return (
    <div className={`${styles.box} ${styles.error}`} role="alert">
      <h2 className={styles.title}>{title}</h2>
      <p>{errorMessage(error)}</p>
      {onRetry && (
        <button type="button" className="btn btn-ghost" onClick={onRetry}>
          Try again
        </button>
      )}
    </div>
  );
}

export function EmptyState({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className={styles.box} role="status">
      <svg viewBox="0 0 64 64" className={styles.icon} aria-hidden="true">
        <circle cx="28" cy="28" r="16" fill="none" stroke="currentColor" strokeWidth="4" />
        <path d="M40 40l12 12" stroke="currentColor" strokeWidth="5" strokeLinecap="round" />
      </svg>
      <h2 className={styles.title}>{title}</h2>
      {children}
    </div>
  );
}
