import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import test from "node:test";
import { setImmediate } from "node:timers/promises";
import { runInNewContext } from "node:vm";

function page(navigation) {
  const document = Object.assign(new EventTarget(), { hidden: false });
  const r4m = {};
  const timers = new Set();
  const schedule = (run, delay) => {
    timers.add(run);
    run.delay = delay;
    return run;
  };
  const clear = (run) => timers.delete(run);
  const context = {
    window: { navigation, __recommend4mePage: r4m },
    location: { href: "https://example.org/book" },
    document,
    setTimeout: schedule,
    clearTimeout: clear,
    setInterval: schedule,
    clearInterval: clear,
  };
  function load(name) {
    runInNewContext(readFileSync(new URL(`extension/${name}.js`, import.meta.url), "utf8"), context);
  }
  function hide(hidden) {
    document.hidden = hidden;
    document.dispatchEvent(new Event("visibilitychange"));
  }
  function tick() {
    for (const timer of [...timers]) {
      timers.delete(timer);
      timer();
    }
  }
  return { context, r4m, load, timers, hide, tick };
}

test("Safari follows chapter changes without polling on browsers with navigation events", () => {
  const navigation = new EventTarget();
  const { context, load, timers } = page(navigation);
  let calls = 0;
  context.R4M_SERVER = "";
  context.GM = { xmlHttpRequest: () => calls++ };
  load("userscript");
  navigation.dispatchEvent(new Event("currententrychange"));
  assert.equal(calls, 1);
  context.location.href += "/2";
  navigation.dispatchEvent(new Event("currententrychange"));
  assert.equal(calls, 2);
  assert.equal(timers.size, 0);
});

test("the address fallback stops in a hidden tab and checks on return", () => {
  const { context, load, timers, hide } = page();
  let calls = 0;
  context.R4M_SERVER = "";
  context.GM = { xmlHttpRequest: () => calls++ };
  load("userscript");
  assert.equal(timers.size, 1);
  hide(true);
  assert.equal(timers.size, 0);
  context.location.href += "/2";
  hide(false);
  assert.equal(calls, 2);
  assert.equal(timers.size, 1);
});

test("pending predictions have one retry and wait for the visible page", async () => {
  const { r4m, load, timers, hide, tick } = page();
  const item = { summary: { source: "books", item: 1, grade: 8 } };
  let calls = 0;
  r4m.apiAnswer = async () => {
    calls++;
    return { status: 202 };
  };
  r4m.enc = String;
  load("page-view");
  load("page-panel");
  r4m.view = { item };
  await Promise.all([r4m.readExplanation(item), r4m.readExplanation(item, true)]);
  assert.equal(timers.size, 1);
  hide(true);
  tick();
  assert.equal(timers.size, 0);
  assert.equal(calls, 2);
  hide(false);
  assert.equal(calls, 3);
  await setImmediate();
  assert.equal([...timers][0].delay, 2000);
});

test("leaving a work cancels its deferred tag refresh", async () => {
  const { context, r4m, load, timers, hide, tick } = page();
  const item = { summary: { source: "books", item: 1 } };
  let calls = 0;
  context.browser = { storage: { local: { get: async () => ({}) } } };
  r4m.enc = String;
  r4m.api = async () => {
    calls++;
    return { tags: [], pending: true };
  };
  load("page-view");
  r4m.render = () => {};
  load("page-tags-by-text");
  await r4m.openByText(item, "tags");
  await setImmediate();
  assert.equal(timers.size, 1);
  hide(true);
  tick();
  r4m.closeOtherDialogs(null);
  hide(false);
  assert.equal(calls, 1);
  assert.equal(timers.size, 0);
});

test("Firefox ignores history updates at the current address", async () => {
  const { context, load } = page();
  let history;
  let injections = 0;
  const ignored = { addListener() {} };
  context.browser = {
    webNavigation: { onDOMContentLoaded: ignored, onHistoryStateUpdated: { addListener: (fn) => { history = fn; } } },
    runtime: { onMessage: ignored },
    scripting: { executeScript: async ({ func, args }) => [{ result: func(...args) }] },
  };
  context.loadSettings = async () => {
    injections++;
    return { enabled: false, decorate: false };
  };
  load("background");
  context.window.__recommend4meAddress = context.location.href;
  const update = () => history({ tabId: 1, frameId: 0, url: context.location.href });
  await update();
  assert.equal(injections, 0);
  context.location.href += "/2";
  await update();
  await update();
  assert.equal(injections, 1);
});

test("card scans ignore unrelated updates and wait in hidden tabs unless paging", () => {
  const { context, r4m, load, timers, hide, tick } = page();
  let observe;
  let scans = 0;
  context.MutationObserver = class {
    constructor(fn) { observe = fn; }
    observe() {}
  };
  context.Element = class {
    closest() { return null; }
    querySelector() { return null; }
  };
  context.document.querySelectorAll = () => {
    scans++;
    return [];
  };
  r4m.view = { decor: { cards: { selector: ".book" } } };
  r4m.pagingGo = () => {};
  r4m.paging = () => false;
  load("page-cards");
  r4m.observeCards();
  const node = new context.Element();
  observe([{ addedNodes: [node] }]);
  assert.equal(timers.size, 0);
  node.closest = (selector) => selector === ".book" ? node : null;
  observe([{ addedNodes: [node] }]);
  hide(true);
  tick();
  assert.equal(scans, 0);
  hide(false);
  assert.equal(scans, 1);
  hide(true);
  r4m.paging = () => true;
  r4m.cardsAnew();
  assert.equal(scans, 2);
});
