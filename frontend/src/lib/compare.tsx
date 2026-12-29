import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';

export const MAX_COMPARE = 3;

export interface CompareItem {
  id: string;
  name: string;
}

interface CompareState {
  items: CompareItem[];
  has(id: string): boolean;
  toggle(item: CompareItem): void;
  remove(id: string): void;
  clear(): void;
  isFull: boolean;
}

const KEY = 'staylens.compare';
const Ctx = createContext<CompareState | null>(null);

function load(): CompareItem[] {
  try {
    const raw = sessionStorage.getItem(KEY);
    const parsed: unknown = raw ? JSON.parse(raw) : [];
    if (!Array.isArray(parsed)) return [];
    return parsed
      .filter((x): x is CompareItem => typeof x?.id === 'string' && typeof x?.name === 'string')
      .slice(0, MAX_COMPARE);
  } catch {
    return [];
  }
}

/** Compare selection, kept in sessionStorage so it survives navigating to a listing and back. */
export function CompareProvider({ children }: { children: ReactNode }) {
  const [items, setItems] = useState<CompareItem[]>(load);

  useEffect(() => {
    try {
      sessionStorage.setItem(KEY, JSON.stringify(items));
    } catch {
      /* storage unavailable — selection just won't persist */
    }
  }, [items]);

  const toggle = useCallback((item: CompareItem) => {
    setItems((cur) =>
      cur.some((x) => x.id === item.id)
        ? cur.filter((x) => x.id !== item.id)
        : cur.length >= MAX_COMPARE
          ? cur
          : [...cur, item],
    );
  }, []);
  const remove = useCallback((id: string) => setItems((cur) => cur.filter((x) => x.id !== id)), []);
  const clear = useCallback(() => setItems([]), []);

  const value = useMemo<CompareState>(
    () => ({
      items,
      has: (id) => items.some((x) => x.id === id),
      toggle,
      remove,
      clear,
      isFull: items.length >= MAX_COMPARE,
    }),
    [items, toggle, remove, clear],
  );
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}

export function useCompare(): CompareState {
  const v = useContext(Ctx);
  if (!v) throw new Error('useCompare must be used inside <CompareProvider>');
  return v;
}

export function compareHref(ids: string[]): string {
  return `/compare?ids=${ids.join(',')}`;
}
