import { useState } from 'react';
import styles from './ListingImage.module.css';

interface Props {
  src: string | null;
  alt: string;
  className?: string;
  eager?: boolean;
}

/** Lazy listing photo with a calm illustrated fallback when the URL is missing or fails to load. */
export function ListingImage({ src, alt, className, eager }: Props) {
  const [failed, setFailed] = useState(false);
  const [loaded, setLoaded] = useState(false);
  const showImg = !!src && !failed;

  return (
    <div className={`${styles.frame} ${className ?? ''}`}>
      <div className={styles.fallback} aria-hidden={showImg && loaded}>
        <svg viewBox="0 0 120 80" className={styles.scene} aria-hidden="true">
          <path d="M0 62 L28 34 L46 50 L72 22 L120 64 L120 80 L0 80 Z" fill="currentColor" opacity="0.22" />
          <path d="M0 70 L36 46 L60 60 L88 40 L120 70 L120 80 L0 80 Z" fill="currentColor" opacity="0.35" />
          <circle cx="94" cy="18" r="7" fill="var(--color-warm)" opacity="0.6" />
        </svg>
        {!showImg && <span className="visually-hidden">{`No photo available for ${alt}`}</span>}
      </div>
      {showImg && (
        <img
          className={`${styles.img} ${loaded ? styles.loaded : ''}`}
          src={src}
          alt={alt}
          loading={eager ? 'eager' : 'lazy'}
          decoding="async"
          referrerPolicy="no-referrer"
          onLoad={() => setLoaded(true)}
          onError={() => setFailed(true)}
        />
      )}
    </div>
  );
}
