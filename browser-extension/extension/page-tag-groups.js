/*
 * A WORK'S TAGS BY THEIR GROUPS (docs/tagging.md, sections 4 and 5): the chips of the facet of tags under the words
 * of their groups, in the groups' order, a group with no value on the work — no answer, no site's tag, no offer — not
 * shown; on a work not graded, the tags of a spoiler group that are of a universe — answers, the sites' tags and the
 * model's offers alike — behind an eye, opened for the work while the page is open.
 *
 * A part of the site as the application's interface: see page.js for how the parts share one namespace.
 */
(() => {
  window.__recommend4mePage = window.__recommend4mePage || {};
  const r4m = window.__recommend4mePage;
  if (r4m.started) return;
  const { api, el, keyOf, render } = r4m;

  /** The group a tag of no group told is shown in: every tag is in one, "misc" till it is sorted. */
  const UNSORTED = "misc";

  /**
   * The groups of the tags in their order, read with the work — { of: "source/item", groups } — or null: a work of no
   * facet of tags, or read before them.
   */
  r4m.tagNotes = null;

  /** The spoiler groups the user opened, by "source/item|group": while the page is open. */
  const opened = new Set();

  /** The groups of the tags read anew for the work [item], when it has a facet of tags. */
  async function readTagNotes(item) {
    if (!item || !(item.facets || []).some((f) => f.tags)) {
      r4m.tagNotes = null;
      return;
    }
    const groups = await api("GET", "/api/tags/groups");
    r4m.tagNotes = { of: keyOf(item), groups: [...groups].sort((a, b) => a.position - b.position) };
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
   * of universes in a group that hides its spoilers; null of any other facet, or before the groups are read.
   */
  function spoilerHidden(item, facet) {
    if (!facet.tags || !notesOf(item)) return null;
    return (v) => ofUniverse(v) && closed(item, groupOf(v));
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

  /** The keys of the groups of the tags of the work [item] in their order; null before they are read. */
  const tagGroupKeys = (item) => notesOf(item)?.groups.map((g) => g.key) || null;

  /**
   * The chips of the facet of tags of the work [item] by their groups — [ordered] as first shown, each { key,
   * value?, group?, tagUniverses?, chip() } — the first offer that came after the work was opened in each group after a
   * quiet line ([later], their keys), "…" of each group after its chips ([moreOf]: its button, or null); null before the
   * groups are read, the line then drawn whole as before.
   */
  function groupedTags(item, ordered, later, moreOf) {
    const notes = notesOf(item);
    if (!notes) return null;
    const box = el("r4m-groups");
    notes.groups.forEach((g) => {
      const chips = ordered.filter((c) => groupOf(c) === g.key);
      if (!chips.length) return;
      const id = `${keyOf(item)}|${g.key}`;
      const shut = closed(item, g.key);
      const shown = chips.filter((c) => !(shut && ofUniverse(c)));
      const hidden = chips.length - shown.length;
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
      const more = moreOf(g.key);
      if (more) row.appendChild(more);
      box.appendChild(row);
    });
    return box;
  }

  /** Whether a value or a candidate of the tags is of any universe, whoever said it. */
  function ofUniverse(v) {
    return (v.tagUniverses || []).length > 0;
  }

  /**
   * Of the work [item]'s facet of tags, a tag found to add of universes none of which is the work's: those universes
   * told, as the web interface tells them beside its name; else nothing.
   */
  function otherUniverse(item, value) {
    const universes = value.tagUniverses || [];
    if (!universes.length) return "";
    const work = r4m.view?.item || item;
    const own = ((work.facets || []).find((f) => f.facet === "universe")?.values || []).filter((v) => v.corrected !== "REMOVED" && !v.offered);
    return universes.some((u) => own.some((v) => v.key === u.value)) ? "" : t("facet.ofUniverse", { name: universes.map((u) => u.name).join(", ") });
  }

  Object.assign(r4m, { readTagNotes, spoilerHidden, groupedTags, tagGroupKeys, otherUniverse });
})();
