import { useCallback, useState } from "react";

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

  const put = useCallback(
    (v: T) => {
      setHeld({ key, value: v });
      try {
        window.localStorage.setItem(key, JSON.stringify(v));
      } catch {
        // Nowhere to keep it: the preference lives until the reload
      }
    },
    [key],
  );

  return [current.value, put];
}
