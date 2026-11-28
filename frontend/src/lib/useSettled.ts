import { useEffect, useState } from "react";

/** How long the typing pauses before what is typed is asked of the server. */
const SETTLE_MS = 250;

/** The [value] as it stands once it has not changed for a quarter of a second: what is asked of the server. */
export function useSettled<T>(value: T): T {
  const [settled, setSettled] = useState(value);
  useEffect(() => {
    const timer = setTimeout(() => setSettled(value), SETTLE_MS);
    return () => clearTimeout(timer);
  }, [value]);
  return settled;
}
