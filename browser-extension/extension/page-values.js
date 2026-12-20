/*
 * A FACET'S VALUES AND THE USER'S ANSWERS ON THEM: a value as a chip, its look by its state, the
 * marks and the ✓ ✕ ↺ beside it, a suggested value; the order they are shown in; what an answer
 * looks like once the application has kept it.
 *
 * A part of the site as the application's interface: see page.js for how the parts share one namespace.
 */
(() => {
  window.__recommend4mePage = window.__recommend4mePage || {};
  const r4m = window.__recommend4mePage;
  if (r4m.started) return;
  const { api, enc, nameOf, el, keyOf, saving, failed, apart, ownButton, withFailure } = r4m;

  /** The facet the application gives every work of a type with universes: the universes of fan fiction. */
  const UNIVERSE = "universe";

  // --- What a change looks like before the application answers ---

  /** Given by the site, the model or a draft before any answer: confirmed by a yes, not added. */
  const given = (v) => (!v.corrected && !v.offered && !v.implied) || v.likely === true || !!v.draftedFrom;

  /**
   * The facets an answer touched as the application says the answers make them ([answered]: its
   * AnsweredFacet), as the page shows them until the work is read anew — the values' chances and the
   * sites' word as shown: a value answered on is the user's — CONFIRMED of one the site, the model
   * or a draft gave, ADDED of any other — or REMOVED, crossed out in its place; one whose answer was
   * taken back is the site's and the model's again, or goes when only the user gave it; one shown no
   * more goes, and so does every other of a facet of one value a value was added to; a tag the work
   * has by a tag under it the user confirmed is marked so — not one the work has of itself — and
   * shown if it was not. [named] — the name of the value answered on, as the page shows it. Answered,
   * a suggestion is no longer one.
   *
   * @param {Api["PageItem"]} item
   * @param {Api["AnsweredFacet"][]} answered
   * @param {{ key: string; name?: string; nameKey?: string; group?: Api["TagGroupKey"]; tagUniverses?: string[] }} [named]
   */
  function facetsShown(item, answered, named) {
    answered.forEach((a) => {
      const f = (item.facets || []).find((x) => x.facet === a.facet);
      if (!f) return;
      const answers = new Map(a.answers.map((x) => [x.key, x]));
      const hidden = new Set(a.hidden);
      const implied = new Set(a.implied.map((x) => x.key));
      const replaced = f.single === true && a.answers.some((x) => x.added);
      f.values = (f.values || []).flatMap((v) => {
        const word = answers.get(v.key);
        if (word) {
          // Who gave it and the marks of a character, as the answer is kept
          const kept = { saidBy: word.saidBy, marks: word.marks, pairMembers: word.pairMembers ?? v.pairMembers, offered: null, implied: null, impliedByAnswer: null };
          if (!word.added) return [{ ...v, ...kept, corrected: "REMOVED" }];
          const corrected = v.corrected === "CONFIRMED" || v.corrected === "ADDED" ? v.corrected : given(v) ? "CONFIRMED" : "ADDED";
          return [{ ...v, ...kept, corrected }];
        }
        if (hidden.has(v.key) || replaced) return [];
        if (v.corrected) return v.corrected === "ADDED" && !given(v) ? [] : [{ ...v, corrected: null, saidBy: null, marks: null }];
        if (implied.has(v.key) && (v.offered || v.implied)) return [{ ...v, implied: true, impliedByAnswer: true, offered: null }];
        // Held by the user's answer on a tag under it no more: its own yes and no, till the work is read anew
        if (v.impliedByAnswer) return [{ ...v, impliedByAnswer: null }];
        return [v];
      });
      const known = new Set(f.values.map((v) => v.key));
      a.answers.filter((x) => !known.has(x.key)).forEach((x) => {
        const name = named?.key === x.key ? named : null;
        // Of a tag, in the group it stood in as it was answered on
        f.values.push({
          key: x.key,
          ref: x.ref,
          name: name?.name || x.name || x.key,
          nameKey: name?.nameKey,
          group: name?.group,
          tagUniverses: name?.tagUniverses,
          corrected: x.added ? "ADDED" : "REMOVED",
          saidBy: x.saidBy,
          marks: x.marks,
          pairMembers: x.pairMembers,
        });
      });
      a.implied.filter((x) => !known.has(x.key) && !answers.has(x.key)).forEach((x) => {
        f.values.push({ key: x.key, ref: x.ref, name: x.name, nameKey: x.nameKey, implied: true, impliedByAnswer: true });
      });
      const s = (item.suggestions || []).find((x) => x.facet === a.facet);
      if (s) s.suggested = (s.suggested || []).filter((x) => !answers.has(x.key));
    });
    const characters = answered.filter((a) => a.facet === "characters" || a.facet === "secondary-characters");
    if (characters.length !== 2) return;
    const marks = characters.flatMap((a) => a.answers.flatMap((v) => v.marks ?? []));
    const pairs = item.facets?.find((f) => f.facet === "pairings");
    for (const v of pairs?.values ?? []) {
      const ref = v.ref;
      if (ref.kind === "pairing") v.marks = marks.filter((m) => ref.pairing.includes(m.character));
    }
  }

  /** What an answer kept says it made of the facets: the FacetAnswer's, or the list the tags by the text answer with. */
  const answeredOf = (answer) => (Array.isArray(answer) ? answer : answer?.facets);

  /**
   * The user's word on a value as shown once kept: by what the application says the answers make
   * of the facets it touched ([facetsShown]) — every answer tells them. [named] — the value as the
   * page shows it. A suggestion answered on is no longer a suggestion.
   */
  const answeredShown = (named) => (item, answer) => facetsShown(item, answeredOf(answer), named);

  /** The user's word on a value taken back, as shown once kept: by what the application says the answers make of the facets. */
  const unansweredShown = () => (item, answer) => facetsShown(item, answeredOf(answer));

  const about = (facet, key) => `${facet}|${key}`;

  /**
   * An answer on a value of a field by its key or its name; not of the tags, the universes, the characters nor the
   * pairings, answered on by their numbers ([answerTag], [answerUniverse], [answerCharacter], [answerPairing]).
   */
  function correct(item, facet, value, added) {
    const s = item.summary;
    return api("PUT", `/api/items/${enc(s.source)}/${enc(s.item)}/corrections/facets`, { facet, ...value, added });
  }

  function uncorrect(item, facet, key) {
    const s = item.summary;
    return api("DELETE", `/api/items/${enc(s.source)}/${enc(s.item)}/corrections/facets?facet=${enc(facet)}&key=${enc(key)}`);
  }

  /** An answer on a tag of the work: by its number ({ tag }), or a name or an entry of a catalogue — the tag found or made. */
  function answerTag(item, tag, added) {
    const s = item.summary;
    return api("PUT", `/api/items/${enc(s.source)}/${enc(s.item)}/corrections/tags`, { ...tag, added });
  }

  /** The answer on a tag of the work, by its number, taken back. */
  function takeBackTag(item, tag) {
    const s = item.summary;
    return api("DELETE", `/api/items/${enc(s.source)}/${enc(s.item)}/corrections/tags?tag=${enc(tag)}`);
  }

  /** An answer on a universe of the work: by the number of its normalized fandom ({ universe }), or by a name of the dictionary. */
  function answerUniverse(item, universe, added) {
    const s = item.summary;
    return api("PUT", `/api/items/${enc(s.source)}/${enc(s.item)}/corrections/universes`, { ...universe, added });
  }

  /** The answer on a universe of the work, by its number, taken back. */
  function takeBackUniverse(item, universe) {
    const s = item.summary;
    return api("DELETE", `/api/items/${enc(s.source)}/${enc(s.item)}/corrections/universes?universe=${enc(universe)}`);
  }

  /**
   * An answer on a character of the [facet] of the work: by the number of its normalized character ({ character }), or
   * by a name — the one the field's search finds by it, else one the user named so, else a new one of that name.
   */
  function answerCharacter(item, facet, character, added) {
    const s = item.summary;
    return api("PUT", `/api/items/${enc(s.source)}/${enc(s.item)}/corrections/characters`, { facet, ...character, added });
  }

  /** The answer on a character of the [facet] of the work, by its number, taken back. */
  function takeBackCharacter(item, facet, character) {
    const s = item.summary;
    return api("DELETE", `/api/items/${enc(s.source)}/${enc(s.item)}/corrections/characters?facet=${enc(facet)}&character=${enc(character)}`);
  }

  /** An answer on a pairing of the work: its two characters by their numbers. */
  function answerPairing(item, characters, added) {
    const s = item.summary;
    return api("PUT", `/api/items/${enc(s.source)}/${enc(s.item)}/corrections/pairings`, { characters, added });
  }

  /** The answer on a pairing of the work, of its two characters by their numbers, taken back. */
  function takeBackPairing(item, pairing) {
    const [a, b] = pairing;
    const s = item.summary;
    return api("DELETE", `/api/items/${enc(s.source)}/${enc(s.item)}/corrections/pairings?a=${enc(a)}&b=${enc(b)}`);
  }

  /**
   * The work has the value [ref] names ([added]) or has it not: answered on the one way its kind is, as the application
   * gives it with every value (ValueRef) — a tag, a universe, a character, a pairing by their numbers, an entry of a
   * catalogue by it (the tag made of it), a value of any other field by its word. Never chosen by which numbers a value
   * happens to carry.
   *
   * @param {string} facet
   * @param {FoundValueRef} ref
   * @param {boolean} added
   */
  function answerValue(item, facet, ref, added) {
    switch (ref.kind) {
      case "tag":
        return answerTag(item, { tag: ref.tag }, added);
      case "entry":
        return answerTag(item, { entry: ref.entry }, added);
      case "universe":
        return answerUniverse(item, { universe: ref.universe }, added);
      case "character":
        return answerCharacter(item, facet, { character: ref.character }, added);
      case "pairing":
        return answerPairing(item, ref.pairing, added);
      case "word":
        return correct(item, facet, { key: ref.key }, added);
      default:
        return unknownKind(ref);
    }
  }

  /**
   * The answer on the value [ref] names taken back, the one way its kind is.
   *
   * @param {string} facet
   * @param {ValueRef} ref
   */
  function unanswerValue(item, facet, ref) {
    switch (ref.kind) {
      case "tag":
        return takeBackTag(item, ref.tag);
      case "universe":
        return takeBackUniverse(item, ref.universe);
      case "character":
        return takeBackCharacter(item, facet, ref.character);
      case "pairing":
        return takeBackPairing(item, ref.pairing);
      case "word":
        return uncorrect(item, facet, ref.key);
      default:
        return unknownKind(ref);
    }
  }

  /**
   * A kind of a value no answer is chosen for: never, by the type — a kind the API adds fails the check of the types
   * till its answer is written (frontend/tsconfig.extension.json).
   *
   * @param {never} ref
   * @returns {never}
   */
  function unknownKind(ref) {
    throw new Error(`No answer on a value named so: ${JSON.stringify(ref)}`);
  }

  function percent(chance) {
    return `${Math.round(chance * 100)}%`;
  }

  /**
   * What goes beside a value the user has not answered on: "site" by one the site gives, the model's
   * chance in small print — amber when the work more likely has it not — and the user's ✓ (it has it) and ✕ (it has it
   * not). A value the user confirmed or added keeps one button that takes the word back, shown
   * when the chip is pointed at; one the user took away has ↺. An answer an AI agent gave says so quietly ("AI", the
   * agent in its title) and takes the owner's ✓ and ✕, either making it the owner's (docs/tagging.md, section 2a).
   */
  function answers(item, facet, v) {
    const out = [];
    if ((facet === "characters" || facet === "secondary-characters") && v.ref?.kind === "character") {
      out.push(r4m.characterMarksButton(item, facet, v));
    }
    const on = about(facet, v.key);
    if (v.corrected && v.saidBy) {
      out.push(Object.assign(el("r4m-chance", null, t("value.agent")), { title: t("value.byAgent", { agent: v.saidBy }) }));
      out.push(ownButton("✓", t("value.yes"), () => answerValue(item, facet, v.ref, true), "r4m-yes", answeredShown(v), on));
      out.push(ownButton("✕", t("value.no"), () => answerValue(item, facet, v.ref, false), "r4m-no", answeredShown(v), on));
      return out;
    }
    if (v.corrected === "REMOVED") {
      out.push(ownButton("↺", t("value.restore"), () => unanswerValue(item, facet, v.ref), "r4m-yes", unansweredShown(), on));
      return out;
    }
    if (v.corrected === "ADDED" || v.corrected === "CONFIRMED") {
      out.push(ownButton("✕", t(v.corrected === "ADDED" ? "value.removeAdded" : "value.unanswer"), () => unanswerValue(item, facet, v.ref), "r4m-undo", unansweredShown(), on));
      return out;
    }
    if (v.implied) {
      // The work has it by a tag under it: marked so, not by a chance of its own; held by the user's yes on that one, no
      // answer of its own — it is the work's while that answer is; one by the site's or the model's tag takes a yes and a no
      out.push(Object.assign(el("r4m-chance", null, "↑"), { title: t("value.implied") }));
      // Drafted as well, as the web interface's ChanceMark: said so beside the ↑
      if (v.draftedFrom) out.push(draftedMark(v, facet));
      if (v.impliedByAnswer) return out;
    } else out.push(...marksOf(v, facet));
    out.push(ownButton("✓", t("value.yes"), () => answerValue(item, facet, v.ref, true), "r4m-yes", answeredShown(v), on));
    out.push(ownButton("✕", t("value.no"), () => answerValue(item, facet, v.ref, false), "r4m-no", answeredShown(v), on));
    return out;
  }

  /** The marks beside a value the user has not answered on: "site" by one the site gives, a draft's word, the model's chance. */
  function marksOf(v, facet) {
    const out = [];
    // The site gives it: told apart from the model's offers, the chance beside it the model's word
    if (v.fromSite && !v.draftedFrom) {
      // Which sites give it, before the note, as the web interface's SiteMark
      const sites = v.sites?.length ? `${v.sites.join(", ")}. ` : "";
      out.push(Object.assign(el("r4m-chance", null, t("value.fromSite")), { title: sites + t("value.fromSiteNote") }));
    }
    if (v.draftedFrom) out.push(draftedMark(v, facet));
    else if (v.chance !== undefined && v.chance !== null) {
      // Under the facet's cutoff learnt of the user's answers: the server's word, not a number of the page's own
      const unlikely = v.likely === false;
      out.push(Object.assign(el("r4m-chance", unlikely ? "r4m-unlikely" : null, percent(v.chance)), {
        title: t(unlikely ? "value.unlikely" : "value.confidence"),
      }));
    }
    return out;
  }

  /**
   * Drafted from the site's value: a universe of a fandom of the site, anything else through the dictionary — said so,
   * not a chance of the model.
   */
  function draftedMark(v, facet) {
    const fandom = facet === UNIVERSE;
    return Object.assign(el("r4m-chance", null, t(fandom ? "value.draftedByFandom" : "value.drafted")), {
      title: t(fandom ? "value.draftedByFandomFrom" : "value.draftedFrom", { from: v.draftedFrom }),
    });
  }

  /** The order a facet's chips of an item were first shown in, by their values' keys: kept while the page is open. */
  const orders = new Map();
  const firstShown = new Map();

  /**
   * The chips of a facet's line in the order first shown — the work's values in the application's
   * order: by the model's chance, the likeliest first, the user's answers aside, a rejected value
   * too, and a tag above another before it; then the suggested, then the candidates "…" showed —
   * whichever a value was then: an answer changes how a value looks, never where it is — a
   * suggestion or a candidate answered on becomes the work's value where it stood — until the page
   * is opened again. A value that comes later goes after them. [values] — anything with a key.
   */
  function stableOrder(item, facet, values) {
    const id = `${keyOf(item)}/${facet}`;
    const order = orders.get(id) || [];
    const known = new Set(order);
    const fresh = values.filter((v) => !known.has(v.key)).map((v) => v.key);
    const all = order.concat(fresh);
    orders.set(id, all);
    if (!firstShown.has(id) && all.length > 0) firstShown.set(id, new Set(all));
    const at = new Map(all.map((k, i) => [k, i]));
    return [...values].sort((a, b) => at.get(a.key) - at.get(b.key));
  }

  /**
   * The first of the offers that came after the values were first shown: the server refills them
   * as they are answered on, and they stand after a quiet line, not among the first.
   */
  function laterOffer(item, facet, values) {
    const later = laterOffers(item, facet, values);
    return values.find((v) => later.has(v.key));
  }

  /** The keys of every offer that came after the values were first shown: in a line of groups, the first of each group stands after the quiet line. */
  function laterOffers(item, facet, values) {
    const first = firstShown.get(`${keyOf(item)}/${facet}`);
    return new Set(first ? values.filter((v) => v.offered && !first.has(v.key)).map((v) => v.key) : []);
  }

  /**
   * A value as a chip, its state told by its look and a sign, not by colour alone: the user's —
   * filled, a ✓ before the name; not answered on — outlined on white, with [answers]; taken away
   * — faded and crossed out. A universe the work is linked to has ↻ to ask the catalogue for its
   * characters again.
   */
  function valueChip(item, facet, v, editable = true) {
    const mine = v.corrected === "ADDED" || v.corrected === "CONFIRMED";
    const chip = el("r4m-chip", mine ? "r4m-mine" : v.corrected === "REMOVED" ? "r4m-removed-chip" : editable ? (v.offered ? "r4m-open r4m-offered" : "r4m-open") : null);
    if (saving.has(about(facet, v.key))) chip.classList.add("r4m-saving");
    if (mine) chip.appendChild(Object.assign(el("r4m-check", null, "✓"), { title: t("value.mine") }));
    chip.appendChild(marksShown(v));
    // What the catalogue says of a universe or a character: the name alone may be of several; of a character, the
    // characters merged into it, shown as it (merged and parted on the screen of a work alone)
    const merged = v.merged?.length ? t("value.merged", { names: v.merged.map((m) => m.name).join(", ") }) : null;
    const title = [v.description, merged].filter(Boolean).join("\n");
    if (title) chip.title = title;
    if (editable) {
      answers(item, facet, v).forEach((e) => {
        chip.appendChild(e);
      });
    }
    let refreshed = null;
    // A universe's entries of the catalogue read again, and their characters when the universe's are read
    if (facet === UNIVERSE && v.corrected !== "REMOVED") {
      const on = `refresh|${v.key}`;
      refreshed = on;
      const b = el("button", `r4m-button${saving.has(on) ? " r4m-saving" : ""}`, "↻");
      b.type = "button";
      b.title = t("universe.refresh");
      b.disabled = saving.has(on);
      b.addEventListener("click", (e) => {
        e.preventDefault();
        e.stopPropagation();
        apart(() => api("POST", "/api/universes/refresh", { universe: v.key }), on);
      });
      chip.appendChild(b);
    }
    return withFailure(chip, refreshed && failed.has(refreshed) ? refreshed : about(facet, v.key));
  }

  /** Prefixes follow their character when a pairing changes order. */
  function marksShown(v) {
    const marks = v.marks ?? [];
    if (!marks.length) return el("span", null, nameOf(v));
    const sex = (m) => m.mark === "male" || m.mark === "female";
    const named = (name, own) => {
      const out = el("span");
      for (const m of [...own.filter(sex), ...own.filter((x) => !sex(x))]) {
        const text = sex(m) ? t(`trait.short.${m.mark}`) : t(`trait.${m.mark}`).toLowerCase();
        const prefix = el("span", m.saidBy ? "r4m-agent-mark" : null, `${text}!`);
        prefix.title = m.saidBy ? t("value.markByAgent", { agent: m.saidBy }) : t("value.markMine");
        out.appendChild(prefix);
      }
      out.append(name);
      return out;
    };
    if (v.ref.kind === "character") return named(nameOf(v), marks);
    if (v.pairMembers?.length !== 2) return el("span", null, nameOf(v));
    const members = v.pairMembers.map((member) => {
      const own = marks.filter((m) => m.character === member.character);
      return { sex: own.find(sex)?.mark ?? member.sex, label: named(member.name, own) };
    });
    if (members[0].sex === "female" && members[1].sex === "male") members.reverse();
    const [a, b] = members;
    const sign = !a.sex || !b.sex ? "" : a.sex === "other" || b.sex === "other" ? "⚧ " : a.sex !== b.sex ? "⚤ " : a.sex === "male" ? "⚣ " : "⚢ ";
    const out = el("span");
    out.append(sign, a.label, " / ", b.label);
    return out;
  }

  /** A suggested value: a dashed chip with its chance, ✓ to add it and ✕ to say the work has it not. */
  function suggestedChip(item, facet, v) {
    const chip = el("r4m-chip", "r4m-suggested");
    chip.title = [v.description, t("value.suggested")].filter(Boolean).join("\n");
    chip.appendChild(el("span", null, nameOf(v)));
    // A null chance shown as none, never as "0%", as in the application
    if (v.chance !== undefined && v.chance !== null) chip.appendChild(el("r4m-chance", null, percent(v.chance)));
    const on = about(facet, v.key);
    // Answered, it stops being a suggestion: shown as the work's value the user added or rejected
    const offered = { key: v.key, name: v.name, nameKey: v.nameKey, group: v.group, tagUniverses: v.tagUniverses, offered: true };
    chip.appendChild(ownButton("✓", t("value.yes"), () => answerValue(item, facet, v.ref, true), "r4m-yes", answeredShown(offered), on));
    chip.appendChild(ownButton("✕", t("value.no"), () => answerValue(item, facet, v.ref, false), "r4m-no", answeredShown(offered), on));
    return withFailure(chip, on);
  }

  Object.assign(r4m, {
    UNIVERSE,
    about,
    answeredShown,
    unansweredShown,
    correct,
    uncorrect,
    answerTag,
    answerUniverse,
    answerCharacter,
    answerPairing,
    answerValue,
    percent,
    answers,
    stableOrder,
    laterOffer,
    laterOffers,
    valueChip,
    suggestedChip,
  });
})();
