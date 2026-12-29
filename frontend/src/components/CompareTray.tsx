import { Link, useLocation } from 'react-router-dom';
import { MAX_COMPARE, compareHref, useCompare } from '../lib/compare';
import styles from './CompareTray.module.css';

export function CompareTray() {
  const { items, remove, clear } = useCompare();
  const { pathname } = useLocation();
  if (items.length === 0 || pathname === '/compare') return null;
  const ready = items.length >= 2;

  return (
    <aside className={styles.tray} aria-label="Compare listings">
      <div className={`container ${styles.inner}`}>
        <div className={styles.count} aria-live="polite">
          <strong>{items.length}</strong> of {MAX_COMPARE} selected
        </div>
        <ul className={styles.list}>
          {items.map((it) => (
            <li key={it.id} className={styles.pill}>
              <span className={styles.pillName}>{it.name}</span>
              <button type="button" className={styles.remove} onClick={() => remove(it.id)} aria-label={`Remove ${it.name} from compare`}>
                ×
              </button>
            </li>
          ))}
        </ul>
        <div className={styles.actions}>
          <button type="button" className={styles.clear} onClick={clear}>
            Clear
          </button>
          {ready ? (
            <Link className="btn" to={compareHref(items.map((i) => i.id))}>
              Compare {items.length}
            </Link>
          ) : (
            <span className="btn" aria-disabled="true" title="Pick at least 2 listings">
              Pick 1 more
            </span>
          )}
        </div>
      </div>
    </aside>
  );
}
