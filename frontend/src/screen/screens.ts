import { useEffect, useState } from "react";

/**
 * THE SCREENS OF THE INTERFACE, each an address of its own: the works of a content type at
 * "/<type>" ("/books", "/games"), the dictionary of universes at "/universes" (one of them at
 * "/universes/<id>"), the pairings of their characters at "/pairings" (the works marked
 * by one at "/pairings/<key>"), the tags of every site at "/tags" (one at "/tags/<key>") — the
 * universes, the pairings and the tags are every type's; the user's grades and marks, the newest first, at
 * "/history"; the works in the background, of every type, at "/tasks". The works of one universe at "/<type>/universe/<id>": the list with its filter of the
 * universe set to that one alone, the address made "/<type>" again. What a page shows is all in its address: opened in
 * another tab, it shows the same. A work's dialog is the "#item=…" over any of them. The server
 * answers every such address with the same page.
 */
export type Screen =
  | {
      kind: "works";
      /** The content type; none at "/" — the one shown last, put in the address ([replaceScreen]). */
      type?: string;
      /** A universe whose works are asked for: the filter of the universes set to it alone, once. */
      universe?: string;
    }
  | { kind: "universes"; universe?: string }
  /** The pairings known ("/pairings"), the works marked by one at "/pairings/<key>". */
  | { kind: "pairings"; pairing?: string }
  | { kind: "tags"; tag?: string }
  | { kind: "history" }
  /** The works in the background, every type's: the queue of the computations ("/tasks"). */
  | { kind: "tasks" }
  /** The models of a content type ("/models/<type>"); of the one shown last at "/models". */
  | { kind: "models"; type?: string }
  /** The works of different sites that may be one, of a content type ("/duplicates/<type>"); of the one shown last at "/duplicates". */
  | { kind: "duplicates"; type?: string }
  /** The normalized authors of a content type ("/authors/<type>"); of the one shown last at "/authors". */
  | { kind: "authors"; type?: string }
  /** The normalized series of a content type ("/series/<type>"); of the one shown last at "/series". */
  | { kind: "series"; type?: string };

export function parseScreen(path: string): Screen {
  const parts = path.split("/").filter((p) => p.length > 0).map((p) => {
    try {
      return decodeURIComponent(p);
    } catch {
      return p;
    }
  });
  if (parts[0] === "universes") return { kind: "universes", universe: parts[1] };
  if (parts[0] === "pairings") return { kind: "pairings", pairing: parts[1] };
  if (parts[0] === "tags") return { kind: "tags", tag: parts.length > 1 ? parts.slice(1).join("/") : undefined };
  if (parts[0] === "history") return { kind: "history" };
  if (parts[0] === "tasks") return { kind: "tasks" };
  if (parts[0] === "models") return { kind: "models", type: parts[1] };
  if (parts[0] === "duplicates") return { kind: "duplicates", type: parts[1] };
  if (parts[0] === "authors") return { kind: "authors", type: parts[1] };
  if (parts[0] === "series") return { kind: "series", type: parts[1] };
  return { kind: "works", type: parts[0], universe: parts[1] === "universe" ? parts[2] : undefined };
}

export function screenHref(screen: Screen): string {
  switch (screen.kind) {
    case "works":
      if (!screen.type) return "/";
      return screen.universe ? `/${encodeURIComponent(screen.type)}/universe/${encodeURIComponent(screen.universe)}` : `/${encodeURIComponent(screen.type)}`;
    case "universes":
      return screen.universe ? `/universes/${encodeURIComponent(screen.universe)}` : "/universes";
    case "pairings":
      // A pairing's key "pair:<a>|<b>" escaped whole: one piece of the address
      return screen.pairing ? `/pairings/${encodeURIComponent(screen.pairing)}` : "/pairings";
    case "tags":
      // A tag's key may hold slashes ("m/m"): each piece escaped, the slashes kept
      return screen.tag ? `/tags/${screen.tag.split("/").map(encodeURIComponent).join("/")}` : "/tags";
    case "history":
      return "/history";
    case "tasks":
      return "/tasks";
    case "models":
      return screen.type ? `/models/${encodeURIComponent(screen.type)}` : "/models";
    case "duplicates":
      return screen.type ? `/duplicates/${encodeURIComponent(screen.type)}` : "/duplicates";
    case "authors":
      return screen.type ? `/authors/${encodeURIComponent(screen.type)}` : "/authors";
    case "series":
      return screen.type ? `/series/${encodeURIComponent(screen.type)}` : "/series";
  }
}

const NAVIGATED = "r4m-navigated";

/**
 * The address made whole — of the works at "/" or of an unknown type, the works of the type shown —
 * put in place of the address, not a step of the history; the work's dialog kept.
 */
export function replaceScreen(screen: Screen) {
  const href = screenHref(screen);
  if (href === window.location.pathname) return;
  window.history.replaceState(null, "", href + window.location.search + window.location.hash);
  window.dispatchEvent(new Event(NAVIGATED));
}

/** Goes to [screen]: a new entry of the history, the work's dialog closed. */
export function navigate(screen: Screen) {
  const href = screenHref(screen);
  if (href === window.location.pathname && !window.location.hash) return;
  window.history.pushState(null, "", href);
  window.dispatchEvent(new Event(NAVIGATED));
}

/** The screen the address names now, followed through the links, Back and Forward. */
export function useScreen(): Screen {
  const [screen, setScreen] = useState(() => parseScreen(window.location.pathname));
  useEffect(() => {
    const update = () => setScreen(parseScreen(window.location.pathname));
    window.addEventListener("popstate", update);
    window.addEventListener(NAVIGATED, update);
    return () => {
      window.removeEventListener("popstate", update);
      window.removeEventListener(NAVIGATED, update);
    };
  }, []);
  return screen;
}

/**
 * The click on a link to a screen: kept by the page — no reload — unless it opens elsewhere (the
 * middle button, Ctrl, Shift, Cmd): those are the browser's, as of any link.
 */
export function followLink(e: React.MouseEvent<HTMLAnchorElement>, screen: Screen) {
  if (e.button !== 0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
  e.preventDefault();
  navigate(screen);
}
