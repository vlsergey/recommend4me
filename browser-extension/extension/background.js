/*
 * THE BROWSER TRACKING MODE: every page the user opens whose address one of the application's
 * sources wants is sent to the application — the DOM as the user sees it, after the scripts of the
 * page have filled it (a reader loads the text of a chapter after the page itself).
 *
 * The application says which addresses it wants (GET /api/capture/patterns); nothing else leaves
 * the browser. A page is sent when it has loaded, and again when its content grows while the user
 * is on it, at most once every few seconds and not after a minute.
 *
 * The answer to a sent page may name requests of the site the application wants made for it (what
 * the site says its tags mean): they are made from the page's own tab and sent back (fetchWanted).
 *
 * AND THE SITE AS THE APPLICATION'S INTERFACE: on the same pages page.js shows what the
 * application knows of the work and lets the user grade it, correct its tags, mark its reviews and
 * pictures (see page.js). Its calls to the application go through here: the page's own origin may
 * not call the application, the extension may.
 */

/**
 * The wanted addresses, as regular expressions, each with the blocks its source's pages fill late
 * (lateBlocks), and when they were asked for.
 */
let patterns = [];
let patternsAt = 0;
const PATTERNS_TTL = 10 * 60 * 1000;

/** What happened to the last pages, for the popup: newest first. */
const recent = [];
const RECENT = 20;

/**
 * The blocks filled late of the source of the application that wants the page (an empty list of a
 * source with none); null — no source wants it.
 */
async function wanted(url) {
  const { server } = await loadSettings();
  if (Date.now() - patternsAt > PATTERNS_TTL) {
    try {
      const response = await fetch(`${server}/api/capture/patterns`);
      if (response.ok) {
        patterns = (await response.json()).flatMap((p) =>
          p.patterns.map((re) => ({ re: new RegExp(`^(?:${re})$`), late: p.lateBlocks ?? [] })),
        );
        patternsAt = Date.now();
      }
    } catch {
      // The application is not running: nothing is wanted until it is
      patterns = [];
      patternsAt = Date.now() - PATTERNS_TTL + 30 * 1000;
    }
  }
  return patterns.find((p) => p.re.test(url))?.late ?? null;
}

// watchPage and pageHtml — what is put into a wanted page — are in watch.js, shared with the
// userscript: the file is put into the page first, the call after it

/**
 * The scripts of the site as the application's interface, in the order given to a page: the
 * extension's words (those of a work's tags after the rest), the parts of page.js — each taking what those before it give — and page.js,
 * which starts it, last. The userscript for Safari puts them together in the same order
 * (UserScriptController.PAGE_PARTS).
 */
const PAGE_SCRIPTS = [
  "i18n.js",
  "i18n-tags.js",
  "page-application.js",
  "page-view.js",
  "page-fold.js",
  "page-changes.js",
  "page-values.js",
  "page-character-marks.js",
  "page-candidates.js",
  "page-scale.js",
  "page-add-field.js",
  "page-site-words.js",
  "page-tags-by-text.js",
  "page-tag-groups.js",
  "page-facets.js",
  "page-panel.js",
  "page-marks.js",
  "page-cards.js",
  "page-paging.js",
  "page-counts.js",
  "page.js",
];

async function inject(tabId, url) {
  const { enabled, decorate } = await loadSettings();
  if (!(enabled || decorate)) return;
  const late = await wanted(url);
  if (!late) return;
  if (enabled) {
    try {
      await browser.scripting.executeScript({ target: { tabId }, files: ["watch.js"] });
      await browser.scripting.executeScript({
        target: { tabId },
        func: (address, blocks) => {
          if (location.href === address) watchPage(blocks);
        },
        args: [url, late],
      });
    } catch (e) {
      console.warn("recommend4me: cannot watch", url, e);
    }
  }
  if (!decorate) return;
  try {
    await browser.scripting.insertCSS({ target: { tabId }, files: ["page.css"] });
    await browser.scripting.executeScript({ target: { tabId }, files: PAGE_SCRIPTS });
  } catch (e) {
    console.warn("recommend4me: cannot show the work on", url, e);
  }
}

// As soon as the page's own markup is there, not after its pictures and fonts: the cards of a list
// get their badges at once. What the page's scripts add later the watcher sends again
browser.webNavigation.onDOMContentLoaded.addListener((details) => {
  if (details.frameId === 0) inject(details.tabId, details.url);
});

// A site that changes its address without loading a page (a reader turning to the next chapter)
browser.webNavigation.onHistoryStateUpdated.addListener(async (details) => {
  if (details.frameId !== 0) return;
  // replaceState can update a reader's position without changing the chapter.
  try {
    const [page] = await browser.scripting.executeScript({
      target: { tabId: details.tabId },
      func: (address) => {
        if (location.href !== address || window.__recommend4meAddress === address) return false;
        window.__recommend4meAddress = address;
        return true;
      },
      args: [details.url],
    });
    if (page?.result) inject(details.tabId, details.url);
  } catch {
    // The page is gone
  }
});

async function capture(url, html, tabId) {
  const { server } = await loadSettings();
  const entry = { url, at: Date.now(), items: [], error: null };
  try {
    const response = await fetch(`${server}/api/capture`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ url, html }),
    });
    if (!response.ok) throw new Error(`HTTP ${response.status}`);
    const result = await response.json();
    entry.items = result.items;
    entry.source = result.source;
    // The chapters whose text the page gave: the user sees it went, not only the work's card
    entry.parts = result.parts || [];
    if (tabId !== undefined) {
      await browser.action.setBadgeBackgroundColor({ color: "#2e7d32", tabId });
      await browser.action.setBadgeText({ text: result.items.length ? String(result.items.length) : "✓", tabId });
      // The page shows the work as the application knows it now
      browser.tabs.sendMessage(tabId, { type: "captured", url }).catch(() => {});
      if (result.wanted?.length) fetchWanted(tabId, result.wanted);
    }
  } catch (e) {
    entry.error = String(e.message || e);
    if (tabId !== undefined) {
      await browser.action.setBadgeBackgroundColor({ color: "#c62828", tabId });
      await browser.action.setBadgeText({ text: "!", tabId });
    }
  }
  recent.unshift(entry);
  recent.length = Math.min(recent.length, RECENT);
  return entry;
}

/** The requests of a site being made now: not made twice when the pages of a tab are sent again meanwhile. */
const fetching = new Set();

/**
 * The requests of the site the application wants made for it ({url, form} — what the site says its
 * tags mean): made from the tab of a page of the site, as the page itself would make them — the
 * site lets the user's browser in, not the application — one after another, and each answer sent
 * back under its url, as a page of no tab. A request that failed is asked again with a later page.
 */
async function fetchWanted(tabId, wanted) {
  const fresh = wanted.filter((w) => !fetching.has(w.url));
  if (!fresh.length) return;
  fresh.forEach((w) => {
    fetching.add(w.url);
  });
  try {
    const [{ result }] = await browser.scripting.executeScript({
      target: { tabId },
      world: "MAIN",
      args: [fresh],
      func: async (asked) => {
        const answers = [];
        for (const w of asked) {
          try {
            const response = await fetch(w.url, w.form
              ? { method: "POST", body: new URLSearchParams(w.form), headers: { "X-Requested-With": "XMLHttpRequest" } }
              : {});
            if (response.ok) answers.push({ url: w.url, text: await response.text() });
          } catch {
            // Not answered: asked again with a later page
          }
          await new Promise((resolve) => setTimeout(resolve, 1000));
        }
        return answers;
      },
    });
    for (const answer of result || []) await capture(answer.url, answer.text);
  } catch (e) {
    console.warn("recommend4me: cannot make the site's requests", e);
  } finally {
    fresh.forEach((w) => {
      fetching.delete(w.url);
    });
  }
}

/**
 * Whether page.js may call the application at [path]: its API, and the reading of its words — the
 * files of an i18n namespace, /i18n/<namespace>/<language>.json.
 */
function callable(method, path) {
  if (typeof path !== "string") return false;
  return path.startsWith("/api/") || ((method || "GET") === "GET" && /^\/i18n\/[\w.-]+\/[\w-]+\.json$/.test(path));
}

/**
 * A call of page.js to the application: only to its API and its words, only from the extension's
 * own scripts. Answers {ok, status, data, error, problem, unreachable}: the body as JSON; of an
 * error the key of its words and their params ({code, params} of the Problem — the interface words
 * it), "error" the detail or the HTTP status for the log; unreachable — the application did not
 * answer at all.
 */
async function call(message, sender) {
  if (sender.id !== browser.runtime.id || !callable(message.method, message.path)) {
    return { ok: false, status: 0, error: "not allowed" };
  }
  const { server } = await loadSettings();
  try {
    const response = await fetch(`${server}${message.path}`, {
      method: message.method || "GET",
      headers: message.body === undefined ? {} : { "Content-Type": "application/json" },
      body: message.body === undefined ? undefined : JSON.stringify(message.body),
    });
    const text = await response.text();
    let data = null;
    try {
      data = text ? JSON.parse(text) : null;
    } catch {
      data = null;
    }
    if (!response.ok) return { ok: false, status: response.status, ...problemOf(data, response.status) };
    return { ok: true, status: response.status, data };
  } catch (e) {
    return { ok: false, status: 0, error: String(e.message || e), unreachable: true };
  }
}

/** What an error's body says: the detail for the log, and the key of its words with their params when it has one. */
function problemOf(data, status) {
  return {
    error: data?.detail || `HTTP ${status}`,
    problem: data?.code ? { code: data.code, params: data.params || {} } : null,
  };
}

browser.runtime.onMessage.addListener((message, sender) => {
  if (message.type === "capture") return capture(message.url, message.html, sender.tab?.id);
  if (message.type === "api") return call(message, sender);
  if (message.type === "server") return loadSettings().then((s) => s.server);
  if (message.type === "language") return loadSettings().then((s) => s.language);
  if (message.type === "recent") return Promise.resolve(recent);
  if (message.type === "status") return status();
  if (message.type === "send-now") return sendNow(message.tabId);
  if (message.type === "whole-text" && sender.id === browser.runtime.id && sender.tab) return wholeText(sender.tab.id, message.url);
  if (message.type === "patterns-changed") {
    patternsAt = 0;
    return Promise.resolve(true);
  }
  return undefined;
});

/** Whether the application answers, and what it wants. */
async function status() {
  const { server, enabled } = await loadSettings();
  try {
    const response = await fetch(`${server}/api/capture/patterns`);
    if (!response.ok) return { server, enabled, ok: false, error: `HTTP ${response.status}` };
    const sources = await response.json();
    return { server, enabled, ok: true, sources: sources.map((s) => s.source) };
  } catch (e) {
    return { server, enabled, ok: false, error: String(e.message || e) };
  }
}

/**
 * The whole text of a work asked from the tab of its page ([wholeTextOf], in the page's own world: the site lets the
 * user's login in) and sent as the page of its address; the source splits it into the work's chapters. Answers
 * {parts} — the chapters whose text it gave — or {error}.
 */
async function wholeText(tabId, url) {
  await browser.scripting.executeScript({ target: { tabId }, world: "MAIN", files: ["watch.js"] });
  const [{ result }] = await browser.scripting.executeScript({
    target: { tabId },
    world: "MAIN",
    args: [url],
    func: (asked) => wholeTextOf(asked),
  });
  if (!result?.text) return { error: result?.error || "no answer" };
  const sent = await capture(url, result.text);
  return sent.error ? { error: sent.error } : { parts: sent.parts };
}

/** The page of a tab sent now, by the popup's button, whatever the patterns say. */
async function sendNow(tabId) {
  await browser.scripting.executeScript({ target: { tabId }, files: ["watch.js"] });
  const [{ result }] = await browser.scripting.executeScript({
    target: { tabId },
    func: () => ({ url: location.href, html: pageHtml() }),
  });
  return capture(result.url, result.html, tabId);
}
