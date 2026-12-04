import { useState } from "react";

/**
 * Whether [open] has been true once: a dialog of a part of the code of its own is drawn — and its part read — at its
 * first opening, and stays after, its closing drawn as any dialog's (#83).
 */
export function useOpenedOnce(open: boolean): boolean {
  const [opened, setOpened] = useState(open);
  // Set as it is drawn, not after: the dialog opens in the same drawing
  if (open && !opened) setOpened(true);
  return opened || open;
}
