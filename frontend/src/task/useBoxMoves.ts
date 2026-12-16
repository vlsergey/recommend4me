import { useLayoutEffect, useRef, useState } from "react";

/** How long the boxes of the graph move to their places when it shows other things; the arrows come back after. */
const MOVE_MS = 600;

/**
 * THE BOXES OF THE GRAPH MOVED, NOT JUMPED, when the user chooses what it shows (owner, 2026-12-16), as the rows of a
 * calm list move (`useCalmUpdates`): where every box stood is [remember]ed before the choice is drawn; drawn, each box
 * moves from where it stood to where it stands now and grows or shrinks to its height, a box new to the graph fades in,
 * and the arrows, drawn at once where the boxes come to, stay hidden while they [moving]. Nothing of the layout is
 * measured: only where a box stood, to move it from there. No move for a user who asked the system for less motion.
 *
 * [shown] names what is drawn — the way it is laid out, its boxes and their heights —: a change of it is when the boxes
 * move. Every box is given [boxRef] of its id.
 */
export function useBoxMoves(shown: string) {
  const boxes = useRef(new Map<string, HTMLElement>());
  const before = useRef<Map<string, DOMRect> | null>(null);
  const [moving, setMoving] = useState(false);

  /** Where every box stands now: what they move from once the graph shows another thing. */
  const remember = () => {
    before.current = new Map([...boxes.current].map(([id, e]) => [id, e.getBoundingClientRect()]));
  };

  // biome-ignore lint/correctness/useExhaustiveDependencies: run once what is shown changed is drawn; it reads the boxes' elements, [shown] is only when
  useLayoutEffect(() => {
    const was = before.current;
    before.current = null;
    if (!was || window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    setMoving(true);
    const ends: [HTMLElement, number][] = [];
    boxes.current.forEach((e, id) => {
      const place = was.get(id);
      e.style.transition = "none";
      if (place === undefined) {
        e.style.opacity = "0";
        return;
      }
      const now = e.getBoundingClientRect();
      ends.push([e, now.height]);
      e.style.transform = `translate(${place.left - now.left}px, ${place.top - now.top}px)`;
      e.style.height = `${place.height}px`;
    });
    const frame = requestAnimationFrame(() => {
      boxes.current.forEach((e) => {
        e.style.transition = `transform ${MOVE_MS}ms ease, height ${MOVE_MS}ms ease, opacity ${MOVE_MS}ms ease`;
        e.style.transform = "";
        e.style.opacity = "";
      });
      // A box ends as high as it is drawn: the height it is given is the one it has
      for (const [e, height] of ends) e.style.height = `${height}px`;
    });
    const stand = setTimeout(() => setMoving(false), MOVE_MS);
    return () => {
      cancelAnimationFrame(frame);
      clearTimeout(stand);
    };
  }, [shown]);

  const boxRef = (id: string) => (e: HTMLElement | null) => {
    if (e) boxes.current.set(id, e);
    else boxes.current.delete(id);
  };
  return { remember, boxRef, moving };
}
