import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import test from "node:test";
import { setImmediate } from "node:timers/promises";
import { runInNewContext } from "node:vm";

class Element extends EventTarget {
  children = [];
  classList = { toggle() {} };
  append(...nodes) { this.children.push(...nodes); }
  appendChild(node) { this.append(node); }
  setAttribute(key, value) { this[key] = value; }
  getAttribute(key) { return this[key]; }
  showModal() { this.open = true; }
  close() {
    this.open = false;
    this.dispatchEvent(new Event("close"));
  }
  remove() {}
  click() { this.dispatchEvent(new Event("click")); }
}

test("saved traits update both pairing members, order and sign, including undo", () => {
  const el = (_tag, _class, text = "") => {
    const node = new Element();
    node.append(text);
    return node;
  };
  const page = { el, nameOf: (v) => v.name, saving: new Set(), withFailure: (chip) => chip };
  const words = { "trait.short.female": "жен", "trait.beta": "Бета" };
  runInNewContext(readFileSync(new URL("extension/page-values.js", import.meta.url), "utf8"), {
    window: { __recommend4mePage: page }, t: (key) => words[key] ?? key,
  });
  const text = (node) => typeof node === "string" ? node : node.children.map(text).join("");
  const pairMembers = [{ character: 3, name: "Гарри Поттер", sex: "male" }, { character: 4, name: "Драко Малфой", sex: "male" }];
  const pair = { ref: { kind: "pairing", pairing: [3, 4] }, pairMembers, name: "⚣ Гарри Поттер / Драко Малфой" };
  const item = { facets: [{ facet: "pairings", values: [pair] }] };
  const show = (...marks) => {
    page.answeredShown()(item, [
      { facet: "characters", answers: [{ marks }] },
      { facet: "secondary-characters", answers: [] },
    ]);
    return text(page.valueChip(item, "pairings", pair, false));
  };
  const female = { character: 3, mark: "female" };
  const beta = { character: 4, mark: "beta", saidBy: "agent" };
  assert.equal(show(female, beta), "⚤ бета!Драко Малфой / жен!Гарри Поттер");
  assert.equal(show(female, beta, { character: 4, mark: "female" }), "⚢ жен!Гарри Поттер / жен!бета!Драко Малфой");
  assert.equal(show(beta), "⚣ Гарри Поттер / бета!Драко Малфой");
  assert.equal(show(), pair.name);
  const character = { ref: { kind: "character", character: 3 }, name: "Гарри Поттер", marks: [female] };
  assert.equal(text(page.valueChip(item, "characters", character, false)), "жен!Гарри Поттер");
});

function page(facet, api) {
  const document = { body: new Element(), createElement: () => new Element() };
  const r4m = { api, enc: encodeURIComponent, nameOf: (value) => value.name };
  const context = {
    document, window: { __recommend4mePage: r4m }, t: (key) => key,
    setTimeout: () => 1, clearTimeout: () => {},
  };
  for (const part of ["view", "changes", "values", "character-marks"]) {
    runInNewContext(readFileSync(new URL(`extension/page-${part}.js`, import.meta.url), "utf8"), context);
    if (part === "view") r4m.render = () => r4m.syncCharacterMarks();
  }
  const character = { key: "42", name: "Драко", ref: { kind: "character", character: 42 } };
  const item = { summary: { source: "books", item: 7 }, facets: [{ facet, values: [character] }] };
  r4m.view = { item };
  return { r4m, item, character, document };
}

for (const facet of ["characters", "secondary-characters"]) {
  test(`${facet}: choose several marks, wait for the server and remove one`, async () => {
    const writes = [];
    const { r4m, item, character, document } = page(facet, (method, path, body) => {
      return new Promise((resolve, reject) => writes.push({ method, path, body, resolve, reject }));
    });
    const chip = r4m.valueChip(item, facet, character);
    const edit = chip.children.find((node) => node.textContent === "✎");
    edit.click();
    await setImmediate();
    const [dialog] = document.body.children;
    const [, note, list] = dialog.children;
    assert.equal(writes.length, 0);
    const choices = list.children.filter((node) => node.type === "button");
    assert.deepEqual(choices.map((node) => node.textContent), ["trait.male", "trait.female", "trait.alpha", "trait.beta", "trait.omega"]);
    const [male, girl, , , omega] = choices;
    const error = list.children[list.children.indexOf(girl) + 1];
    const save = async (marks) => {
      const answers = [{ ...character, added: true, marks: marks.map((mark) => ({ character: 42, mark })) }];
      writes.at(-1).resolve({ facets: [{ facet, answers, hidden: [], implied: [] }] });
      await setImmediate();
    };
    girl.click();
    await setImmediate();
    assert.equal(girl.disabled, true);
    assert.equal(omega.disabled, false);
    assert.equal(girl["aria-pressed"], "false");
    assert.equal(writes[0].method, "PUT");
    assert.equal(writes[0].path, "/api/items/books/7/corrections/marks");
    assert.deepEqual({ ...writes[0].body }, { facet, character: 42, mark: "female", marked: true });
    await save(["female"]);
    assert.equal(note.hidden, true);
    assert.equal(girl["aria-pressed"], "true");
    omega.click();
    await setImmediate();
    await save(["female", "omega"]);
    girl.click();
    await setImmediate();
    assert.equal(writes[2].body.marked, false);
    writes[2].reject(new Error("offline"));
    await setImmediate();
    assert.equal(error.textContent, "common.failed");
    assert.equal(girl["aria-pressed"], "true");
    girl.click();
    await setImmediate();
    await save(["omega"]);
    assert.equal(girl["aria-pressed"], "false");
    assert.equal(omega["aria-pressed"], "true");
    male.click();
    await setImmediate();
    await save(["male", "omega"]);
    girl.click();
    await setImmediate();
    await save(["female", "omega"]);
    assert.equal(male["aria-pressed"], "false");
    assert.equal(girl["aria-pressed"], "true");
    assert.equal(omega["aria-pressed"], "true");
    assert.equal(dialog.open, true);
    r4m.view = null;
    r4m.syncCharacterMarks();
    assert.equal(dialog.open, false);
  });
}
