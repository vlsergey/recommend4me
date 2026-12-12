/*
 * MORE CANDIDATES OF A FACET, "…": the values the model offers beyond those the line shows, read as
 * many as asked for and shown as suggestions; of the characters and the pairings, those the work's
 * texts name most besides.
 *
 * A part of the site as the application's interface: see page.js for how the parts share one namespace.
 */
(() => {
  window.__recommend4mePage = window.__recommend4mePage || {};
  const r4m = window.__recommend4mePage;
  if (r4m.started) return;
  const { api, enc, el, render, suggestedChip } = r4m;

  /**
   * How many times the user pressed "…" of a facet of a work, by the work and the facet ([asked]) —
   * kept while the page is open, another work's never shown for this one — and the candidates read for them, the likeliest first, with how many were asked of the server
   * ({ limit, named }): so many as are shown, not every one — of the tags, some 8 600, 2.4 MB, read
   * again after every answer, more than an iPad takes.
   */
  const more = new Map();
  const candidatesOf = new Map();
  const candidatesRead = new Map();
  /** The presses of "…" at work, by the work and the facet: the button busy while its own reading is. */
  const reading = new Set();

  /** The key of the facet [facet] of the work [item] in the maps above — of the tags, of one [group] of them. */
  const asked = (item, facet, group) => `${ofWork(item)}${facet}|${group || ""}`;

  /** The beginning of the keys of the work [item] in the maps above. */
  const ofWork = (item) => `${item.summary.source}/${item.summary.item}|`;

  /** How many more a press of "…" shows. */
  const MORE_STEP = 5;
  /**
   * Of the characters and the pairings, which the work's texts name: how many more of the likeliest
   * a press of "…" shows, and how many more of those the texts name most (3 times at least). The
   * texts are counted for this alone: no model reads them.
   */
  const MORE_LIKELIEST = 2;
  const MORE_NAMED = 2;
  const BY_TEXT = new Set(["characters", "secondary-characters", "pairings"]);

  /**
   * The likeliest [limit] candidates of the facet — of the tags, of the [group] alone when one is given — and the [named]
   * most named by the work's texts besides, read and kept.
   */
  async function readCandidates(item, facet, group, limit, named) {
    const s = item.summary;
    const key = asked(item, facet, group);
    candidatesRead.set(key, { facet, group, limit, named });
    try {
      const besides = (named ? `&named=${named}` : "") + (group ? `&group=${enc(group)}` : "");
      candidatesOf.set(key, await api("GET", `/api/items/${enc(s.source)}/${enc(s.item)}/candidates?facet=${enc(facet)}&limit=${limit}${besides}`));
    } catch {
      // A facet the model does not work on has none to show
      candidatesOf.set(key, []);
    }
  }

  /** The keys of the facets of the work [item] — of the tags, of their groups — the user asked for more candidates of. */
  const askedOf = (item) => [...more.keys()].filter((k) => k.startsWith(ofWork(item)));

  /** Whether the user has asked for more candidates of any facet of the work [item]. */
  const candidatesAsked = (item) => askedOf(item).length > 0;

  /** The candidates asked for read anew, as many as were: an answer changes which the work may yet have. */
  async function rereadCandidates(item) {
    for (const key of askedOf(item)) {
      const read = candidatesRead.get(key);
      await readCandidates(item, read.facet, read.group, read.limit, read.named);
    }
  }

  /**
   * The candidates the user asked to see more of — those the line does not show yet ([shown]
   * keys), as many as asked, as suggestions — and "…" to see [MORE_STEP] more, while there are. Of
   * the characters and the pairings ([BY_TEXT]) a press shows [MORE_LIKELIEST] more of the likeliest
   * and [MORE_NAMED] more the work's texts name most — 3 times at least, with how many — each once.
   * The chips by their keys, for the line to order with its others (stableOrder): one answered on
   * stays where it stood; the button, or null when there are no more. Of the tags by their groups,
   * "…" of each [group] reads its own, [shown] its values (owner, 2026-12-12: the rules of the
   * candidates are of the groups, not of all the tags at once).
   */
  function moreOf(item, facet, shown, group) {
    const byText = BY_TEXT.has(facet);
    const key = asked(item, facet, group);
    const presses = more.get(key) || 0;
    const likeliestStep = byText ? MORE_LIKELIEST : MORE_STEP;
    const namedStep = byText ? MORE_NAMED : 0;
    const all = candidatesOf.get(key);
    const read = candidatesRead.get(key);
    const likeliest = (all || []).filter((c) => c.named !== true);
    const named = (all || []).filter((c) => c.named === true);
    const rest = likeliest.filter((c) => !shown.has(c.key));
    const restNamed = named.filter((c) => !shown.has(c.key));
    const show = (c, byCount) => ({
      key: c.key,
      // Of a tag, the group it stands in and the universes it is of
      group: c.group,
      tagUniverses: c.tagUniverses,
      chip: () => {
        const chip = suggestedChip(item, facet, c);
        const count = mentionsText(c.mentions);
        chip.title = [c.description, count ? t("candidate.title", { mentions: count }) : t("value.suggested")].filter(Boolean).join("\n");
        // The most named: with how many times, after the chance
        if (byCount && c.mentions) chip.insertBefore(el("r4m-mentions", null, `${c.mentions}×`), chip.querySelector(".r4m-yes"));
        return chip;
      },
    });
    const chips = [...rest.slice(0, likeliestStep * presses).map((c) => show(c, false)), ...restNamed.slice(0, namedStep * presses).map((c) => show(c, true))];
    // Fewer read than asked for: there are no more
    const done = all && read && likeliest.length < read.limit && rest.length <= likeliestStep * presses &&
      (!byText || (named.length < read.named && restNamed.length <= namedStep * presses));
    if (done) return { chips, button: null };
    const b = el("button", reading.has(key) ? "r4m-button r4m-more r4m-saving" : "r4m-button r4m-more", "…");
    b.type = "button";
    b.disabled = reading.has(key);
    // One key, not a word of every plural form: the counts are always the same, the words written for them
    b.title = byText ? t("candidate.moreByText", { likeliest: MORE_LIKELIEST, named: MORE_NAMED }) : t("candidate.more", { count: MORE_STEP });
    b.addEventListener("click", async (e) => {
      e.preventDefault();
      e.stopPropagation();
      if (reading.has(key)) return;
      const next = presses + 1;
      // The line's values may be among the candidates: so many more read; busy, and drawn so, till they are
      reading.add(key);
      render();
      try {
        await readCandidates(item, facet, group, shown.size + likeliestStep * next, byText ? shown.size + namedStep * next : undefined);
        more.set(key, next);
      } finally {
        reading.delete(key);
        render();
      }
    });
    return { chips, button: b };
  }

  /** The keys of the values a facet's line shows: the work's, the user's, the suggested. */
  function shownKeys(facet, suggestions) {
    return new Set([...(facet.values || []), ...(suggestions?.suggested || [])].map((v) => v.key));
  }

  /** "mentioned 3 times" — how often the work's texts name a candidate; empty when they were not counted. */
  function mentionsText(n) {
    if (n === undefined || n === null) return "";
    if (n === 0) return t("candidate.notMentioned");
    return t("candidate.mentions", { count: n });
  }

  Object.assign(r4m, { candidatesAsked, rereadCandidates, moreOf, shownKeys, mentionsText });
})();
