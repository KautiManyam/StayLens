import { useId, useState, type FormEvent } from 'react';
import styles from './QuestionForm.module.css';

interface Props {
  label: string;
  placeholder: string;
  suggestions: string[];
  busy: boolean;
  onAsk: (question: string) => void;
  initial?: string;
  submitLabel?: string;
}

/** Shared "ask the reviews" input with suggested questions. Enter submits. */
export function QuestionForm({ label, placeholder, suggestions, busy, onAsk, initial = '', submitLabel = 'Ask' }: Props) {
  const [q, setQ] = useState(initial);
  const id = useId();
  const trimmed = q.trim();

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (trimmed && !busy) onAsk(trimmed);
  };

  return (
    <form className={styles.form} onSubmit={submit} role="search" aria-label={label}>
      <label htmlFor={id} className={styles.label}>
        {label}
      </label>
      <div className={styles.row}>
        <input
          id={id}
          className={styles.input}
          type="text"
          value={q}
          maxLength={500}
          placeholder={placeholder}
          onChange={(e) => setQ(e.target.value)}
          autoComplete="off"
        />
        <button type="submit" className="btn" disabled={!trimmed || busy}>
          {busy ? 'Reading reviews…' : submitLabel}
        </button>
      </div>
      {suggestions.length > 0 && (
        <div className={styles.suggestions}>
          <span className={styles.try} id={`${id}-try`}>
            Try:
          </span>
          <ul aria-labelledby={`${id}-try`}>
            {suggestions.map((s) => (
              <li key={s}>
                <button
                  type="button"
                  className={styles.suggestion}
                  disabled={busy}
                  onClick={() => {
                    setQ(s);
                    onAsk(s);
                  }}
                >
                  {s}
                </button>
              </li>
            ))}
          </ul>
        </div>
      )}
    </form>
  );
}
