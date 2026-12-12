/*
 * THE BOXES PUT INTO THE SITE'S PAGE, FOLDED SO AS NOT TO STAND IN THE WAY OF READING (owner, 2026-12-13): the panel
 * and every facet's block have "▼" first in their head; pressed, the box shows its head alone, "▶" unfolding it.
 * Kept for the site — in the page's own localStorage, which is of the site's origin —: a box folded stays folded on
 * every page of the site, and on the other sites as it was there.
 *
 * A part of the site as the application's interface: see page.js for how the parts share one namespace.
 */
(() => {
  window.__recommend4mePage = window.__recommend4mePage || {};
  const r4m = window.__recommend4mePage;
  if (r4m.started) return;
  const { el } = r4m;

  /** The key of the site's localStorage the names of the folded boxes are kept under. */
  const FOLDED = "recommend4me.folded";

  /** The names of the boxes folded on this site; none when the site's storage is not given to the page. */
  function folded() {
    try {
      return new Set(JSON.parse(localStorage.getItem(FOLDED) || "[]"));
    } catch {
      return new Set();
    }
  }

  /** Keeps the box [name] folded or not for the site; a site refusing its storage keeps it for the page alone. */
  function keepFolded(name, fold) {
    const names = folded();
    if (fold) names.add(name);
    else names.delete(name);
    try {
      localStorage.setItem(FOLDED, JSON.stringify([...names]));
    } catch {
      // The storage refused (full, or turned off for the site): the box is folded as pressed till the page is left
    }
  }

  /**
   * The button folding [box], named [name] for the site, to be put first in its head: the box drawn folded when it
   * was, the press folding or unfolding it at once — nothing is read nor drawn anew.
   */
  function foldButton(box, name) {
    const button = el("button", "r4m-fold");
    button.type = "button";
    const show = (fold) => {
      box.classList.toggle("r4m-folded", fold);
      button.textContent = fold ? "▶" : "▼";
      button.title = t(fold ? "fold.open" : "fold.close");
      button.setAttribute("aria-expanded", String(!fold));
    };
    show(folded().has(name));
    button.addEventListener("click", (e) => {
      e.preventDefault();
      e.stopPropagation();
      const fold = !box.classList.contains("r4m-folded");
      keepFolded(name, fold);
      show(fold);
    });
    return button;
  }

  Object.assign(r4m, { foldButton });
})();
