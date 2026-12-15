import { useCallback, useEffect, useState } from "react";

/** The event a preference chosen is told by to every other place of the page holding the same key. */
const CHANGED = "pref-changed";

/** The preference kept under [key], or [fallback] of none or of no storage to read. */
function read<T>(key: string, fallback: T): T {
  try {
    const raw = window.localStorage.getItem(key);
    return raw === null ? fallback : (JSON.parse(raw) as T);
  } catch {
    return fallback;
  }
}

/**
 * A small display preference that survives a reload (theme, view mode). Reads and writes are
 * wrapped in try/catch: in a private window access to localStorage itself throws, and the
 * preference then lives until the reload instead of breaking the page. Of another [key] — the
 * preference of another type, another list — its own value, read anew.
 */
export function usePref<T>(key: string, fallback: T): [T, (v: T) => void] {
  const [held, setHeld] = useState<{ key: string; value: T }>(() => ({ key, value: read(key, fallback) }));
  let current = held;
  if (held.key !== key) {
    current = { key, value: read(key, fallback) };
    setHeld(current);
  }

  // Of the same key chosen elsewhere on the page — the queue and the graph of the background works share how often they
  // read —: that choice taken here too
  useEffect(() => {
    const told = (e: Event) => {
      const { detail } = e as CustomEvent<{ key: string; value: T }>;
      if (detail.key === key) setHeld({ key, value: detail.value });
    };
    window.addEventListener(CHANGED, told);
    return () => window.removeEventListener(CHANGED, told);
  }, [key]);

  const put = useCallback(
    (v: T) => {
      setHeld({ key, value: v });
      try {
        window.localStorage.setItem(key, JSON.stringify(v));
      } catch {
        // Nowhere to keep it: the preference lives until the reload
      }
      window.dispatchEvent(new CustomEvent(CHANGED, { detail: { key, value: v } }));
    },
    [key],
  );

  return [current.value, put];
}
