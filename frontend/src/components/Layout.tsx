import { Link, Outlet } from 'react-router-dom';
import { isMockMode } from '../api';
import { CompareTray } from './CompareTray';
import styles from './Layout.module.css';

export function Layout() {
  return (
    <div className={styles.shell}>
      <a className={styles.skip} href="#main">
        Skip to content
      </a>
      <header className={styles.header}>
        <div className={`container ${styles.headerInner}`}>
          <Link to="/" className={styles.brand} aria-label="StayLens home">
            <svg className={styles.logo} viewBox="0 0 32 32" aria-hidden="true">
              <rect width="32" height="32" rx="8" fill="currentColor" />
              <circle cx="14" cy="14" r="6.5" fill="none" stroke="var(--color-surface)" strokeWidth="2.5" />
              <path d="M19 19l6 6" stroke="var(--color-warm)" strokeWidth="3" strokeLinecap="round" />
            </svg>
            <span>StayLens</span>
          </Link>
          <span className={styles.tagline}>Asheville stays, searched by what guests actually said</span>
          {isMockMode && (
            <span className={styles.mockBadge} title="VITE_MOCK=1: serving sample data, not the backend">
              Mock data
            </span>
          )}
        </div>
      </header>

      <main id="main" className={styles.main} tabIndex={-1}>
        <Outlet />
      </main>

      <CompareTray />

      <footer className={styles.footer}>
        <div className={`container ${styles.footerInner}`}>
          <p>
            Data:{' '}
            <a href="https://insideairbnb.com" target="_blank" rel="noopener noreferrer">
              Inside Airbnb
            </a>
            , CC BY 4.0. Reviews are redacted of personal information.
          </p>
          <p className="muted">StayLens is a demo. AI answers cite guest reviews and may abstain.</p>
        </div>
      </footer>
    </div>
  );
}
