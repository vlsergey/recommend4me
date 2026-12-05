/*
 * THE COUNTS OF AN AUTHOR'S WORKS on the author's own page of a site ([view.authorCounts]): by every
 * count of the site's menu — the works the author wrote, co-wrote, beta-read — a mark when the
 * application keeps another number of them, so the user knows the site's list is worth opening and
 * sending anew. A count the page was never sent with yet is not told: the page is read anew once
 * it is sent (page.js).
 *
 * A part of the site as the application's interface: see page.js for how the parts share one namespace.
 */
(() => {
  window.__recommend4mePage = window.__recommend4mePage || {};
  const r4m = window.__recommend4mePage;
  if (r4m.started) return;
  const { el } = r4m;

  /** A mark after every count of the page that differs from the works kept. */
  function authorCounts(view) {
    (view.authorCounts || []).forEach((count) => {
      if (count.seen === undefined || count.seen === null || count.seen === count.kept) return;
      document.querySelectorAll(count.selector).forEach((shown) => {
        const mark = el("span", "r4m-count-differs", t("counts.kept", { count: count.kept }));
        mark.title = t("counts.keptTitle", { seen: count.seen, count: count.kept });
        shown.insertAdjacentElement("afterend", mark);
      });
    });
  }

  Object.assign(r4m, { authorCounts });
})();
