/*
 * A WORK'S TAGS BY THEIR GROUPS (docs/tagging.md, sections 4 and 5): the chips of the facet of tags under the words
 * of their groups, in the groups' order, a group with no value on the work — no answer, no site's tag, no offer — and
 * no statement not shown; on a work not graded, the tags of a spoiler group that are of a universe — answers, the
 * sites' tags and the model's offers alike — and the group's statements behind an eye, opened for the work while the
 * page is open; the AI's statements of each group folded to a line, opened by a press.
 *
 * A part of the site as the application's interface: see page.js for how the parts share one namespace.
 */
(() => {
  window.__recommend4mePage = window.__recommend4mePage || {};
  const r4m = window.__recommend4mePage;
  if (r4m.started) return;
  const { api, enc, el, keyOf, render } = r4m;

  /** The group a tag of no group told is shown in: every tag is in one, "misc" till it is sorted. */
  const UNSORTED = "misc";

  /**
   * The groups of the tags in their order and what the AI read of the work, read with the work — { of: "source/item",
   * groups, statements } — or null: a work of no facet of tags, or read before them.
   */
  r4m.tagNotes = null;

  /** The spoiler groups the user opened, by "source/item|group", and the groups whose statements are unfolded: while the page is open. */
  const opened = new Set();
  const unfolded = new Set();

  /** The groups of the tags and the statements of the work [item] read anew, when it has a facet of tags. */
  async function readTagNotes(item) {
    if (!item || !(item.facets || []).some((f) => f.tags)) {
      r4m.tagNotes = null;
      return;
    }
    const s = item.summary;
    const [groups, statements] = await Promise.all([
      api("GET", "/api/tags/groups"),
      // What the AI read is shown when it is there: the tags are shown without it all the same
      api("GET", `/api/items/${enc(s.source)}/${enc(s.item)}/statements`).catch(() => []),
    ]);
    r4m.tagNotes = { of: keyOf(item), groups: [...groups].sort((a, b) => a.position - b.position), statements };
  }

  /** The notes of the tags of the work [item] as read for it; null when they are not. */
  const notesOf = (item) => (r4m.tagNotes && r4m.tagNotes.of === keyOf(item) ? r4m.tagNotes : null);

  const groupOf = (v) => v.group || UNSORTED;

  /** Whether the group [group] of the work [item] hides its spoilers now: a spoiler group of a work not graded, not opened. */
  function closed(item, group) {
    const notes = notesOf(item);
    const spoiler = notes?.groups.some((g) => g.key === group && g.spoiler);
    return !!spoiler && !item.summary.grade && !opened.has(`${keyOf(item)}|${group}`);
  }

  /**
   * Of the facet of tags of the work [item] whose groups are read, whether a value is hidden behind the eye now — a tag
   * of a universe in a group that hides its spoilers; null of any other facet, or before the groups are read.
   */
  function spoilerHidden(item, facet) {
    if (!facet.tags || !notesOf(item)) return null;
    return (v) => !!v.tagUniverse && closed(item, groupOf(v));
  }

  /** A statement of the AI: its text, the role of a character, its quote, its place as a link, the values found saying it or the tag proposed. */
  function statementLine(s) {
    const line = el("r4m-statement");
    line.title = t("statements.reader", { reader: s.reader });
    line.appendChild(el("span", null, s.text));
    if (s.quote) line.appendChild(el("q", "r4m-muted", s.quote));
    if (s.url) {
      const a = el("a", "r4m-statement-place", s.place || t("statements.place"));
      a.href = s.url;
      a.target = "_blank";
      a.rel = "noreferrer";
      line.appendChild(a);
    } else if (s.place) line.appendChild(el("span", "r4m-muted", `— ${s.place}`));
    if (s.values?.length) line.appendChild(el("span", "r4m-muted", `→ ${s.values.map((v) => v.name).join(", ")}`));
    if (s.proposed) line.appendChild(el("span", "r4m-muted", t("statements.proposed", { name: s.proposed })));
    return line;
  }

  /** A small button of a group's line that changes what the page shows, drawn anew at once: nothing is sent. */
  function lineButton(text, title, className, press) {
    const b = el("button", `r4m-button ${className}`, text);
    b.type = "button";
    b.title = title;
    b.addEventListener("click", (e) => {
      e.preventDefault();
      e.stopPropagation();
      press();
      render();
    });
    return b;
  }

  /**
   * The chips of the facet of tags [facet] of the work [item] by their groups — [ordered] as first shown, each { key,
   * value?, group?, tagUniverse?, chip() } — the first offer that came after the work was opened in each group after a
   * quiet line ([later], their keys); null before the groups are read, the line then drawn whole as before.
   */
  function groupedTags(item, facet, ordered, later) {
    const notes = notesOf(item);
    if (!notes) return null;
    const box = el("r4m-groups");
    notes.groups.forEach((g) => {
      const chips = ordered.filter((c) => groupOf(c) === g.key);
      const said = notes.statements.filter((s) => s.facet === facet.facet && groupOf(s) === g.key);
      if (!chips.length && !said.length) return;
      const id = `${keyOf(item)}|${g.key}`;
      const shut = closed(item, g.key);
      const shown = chips.filter((c) => !(shut && c.tagUniverse));
      const hidden = chips.length - shown.length + (shut ? said.length : 0);
      const row = el("r4m-group");
      row.appendChild(el("r4m-group-name", null, t(`group.${g.key}`)));
      const firstLater = shown.find((c) => later.has(c.key));
      shown.forEach((c) => {
        if (c === firstLater) row.appendChild(Object.assign(el("r4m-later"), { title: t("facet.laterOffers") }));
        row.appendChild(c.chip());
      });
      if (hidden) {
        row.appendChild(lineButton(`👁 ${hidden}`, t("spoiler.title"), "r4m-eye", () => opened.add(id)));
      }
      const open = !shut && said.length > 0 && unfolded.has(id);
      if (!shut && said.length) {
        const text = `${t("statements.folded", { count: said.length })} ${open ? "▾" : "▸"}`;
        row.appendChild(lineButton(text, t("statements.title"), "r4m-said-toggle", () => (open ? unfolded.delete(id) : unfolded.add(id))));
      }
      box.appendChild(row);
      if (open) {
        const list = el("r4m-statements");
        said.forEach((s) => {
          list.appendChild(statementLine(s));
        });
        box.appendChild(list);
      }
    });
    return box;
  }

  /**
   * Of the work [item]'s facet of tags, a tag found to add of a universe none of the work's: that universe told, as the
   * web interface tells it beside its name; else nothing.
   */
  function otherUniverse(item, value) {
    const universe = value.tagUniverse;
    if (!universe) return "";
    const work = r4m.view?.item || item;
    const own = ((work.facets || []).find((f) => f.facet === "universe")?.values || []).filter((v) => v.corrected !== "REMOVED" && !v.offered);
    return own.some((v) => v.key === universe.value) ? "" : t("facet.ofUniverse", { name: universe.name });
  }

  Object.assign(r4m, { readTagNotes, spoilerHidden, groupedTags, otherUniverse });
})();
