/*
 * THE USERSCRIPT FOR SAFARI ON THE IPAD, run by the Userscripts app: what the background script
 * of the Firefox extension does, done in the page itself. Not a part of the Firefox extension — its
 * manifest does not name it; the application puts it together with i18n.js, watch.js and page.js
 * (its parts, page-*.js, and page.js last) into recommend4me.user.js
 * (GET /userscript/recommend4me.user.js), with these given:
 *
 *   R4M_SERVER — where the application was asked for the script, the address the iPad reaches it at;
 *   R4M_CSS    — page.css;
 *   runPage()  — the parts of page.js and page.js, in the order the background script gives them.
 *
 * The calls to the application go through GM.xmlHttpRequest: the userscript's own requests, not
 * bound by the page's origin, as the extension's background script is not. The requests of the
 * site the application wants made for it go through the page's own fetch, as the site's.
 */

/** The listeners of messages page.js registers: told when the page was sent and saved. */
const listeners = [];

/** A call to the application; answers {ok, status, data, error, problem, unreachable} as the extension's background script does. */
function request(method, path, body) {
  return new Promise((resolve) => {
    const failed = () => resolve({ ok: false, status: 0, error: "no answer", unreachable: true });
    GM.xmlHttpRequest({
      method,
      url: `${R4M_SERVER}${path}`,
      headers: body === undefined ? {} : { "Content-Type": "application/json" },
      data: body === undefined ? undefined : JSON.stringify(body),
      onload: (response) => {
        let data = null;
        try {
          data = response.responseText ? JSON.parse(response.responseText) : null;
        } catch {
          data = null;
        }
        const ok = response.status >= 200 && response.status < 300;
        resolve(ok ? { ok, status: response.status, data } : {
          ok,
          status: response.status,
          error: data?.detail || `HTTP ${response.status}`,
          problem: data?.code ? { code: data.code, params: data.params || {} } : null,
        });
      },
      onerror: failed,
      ontimeout: failed,
    });
  });
}

/** Whether page.js may call the application at [path]: its API, and the files of its words (as the background script's callable). */
function callable(method, path) {
  if (typeof path !== "string") return false;
  return path.startsWith("/api/") || ((method || "GET") === "GET" && /^\/i18n\/[\w.-]+\/[\w-]+\.json$/.test(path));
}

/** The requests of the site being made now: not made twice when the page is sent again meanwhile. */
const fetching = new Set();

/**
 * The requests of the site the application wants made for it ({url, form} — what the site says its
 * tags mean), as the extension's background script makes them: from this page, one after another,
 * each answer sent back under its url. A request that failed is asked again with a later page.
 */
async function fetchWanted(wanted) {
  const fresh = wanted.filter((w) => !fetching.has(w.url));
  fresh.forEach((w) => {
    fetching.add(w.url);
  });
  for (const w of fresh) {
    try {
      const response = await fetch(w.url, w.form
        ? { method: "POST", body: new URLSearchParams(w.form), headers: { "X-Requested-With": "XMLHttpRequest" } }
        : {});
      if (response.ok) await request("POST", "/api/capture", { url: w.url, html: await response.text() });
    } catch {
      // Not answered: asked again with a later page
    }
    fetching.delete(w.url);
    await new Promise((resolve) => setTimeout(resolve, 1000));
  }
}

/** The pages this page sent, newest first. */
const sentPages = [];

/** The stand-in of the extension's API that watch.js and the parts of page.js call. */
// biome-ignore lint/correctness/noUnusedVariables: called by watch.js and the parts of page.js, put together with this file by UserScriptController
const browser = {
  runtime: {
    sendMessage: async (message) => {
      if (message.type === "server") return R4M_SERVER;
      // No options page on the iPad: the browser's language
      if (message.type === "language") return "";
      if (message.type === "api") {
        if (!callable(message.method, message.path)) return { ok: false, status: 0, error: "not allowed" };
        return request(message.method || "GET", message.path, message.body);
      }
      // The pages sent, as the extension's background script tells them: page.js may start listening after the first is sent
      if (message.type === "recent") return sentPages;
      if (message.type === "capture") {
        const at = Date.now();
        const sent = await request("POST", "/api/capture", { url: message.url, html: message.html });
        if (sent.ok) sentPages.unshift({ url: message.url, at, error: null });
        // The page shows the work as the application knows it now
        if (sent.ok) {
          listeners.forEach((listener) => {
            listener({ type: "captured", url: message.url });
          });
        }
        if (sent.ok && sent.data?.wanted?.length) fetchWanted(sent.data.wanted);
        return sent;
      }
      // The whole text of a work, asked by the page's own fetch, sent as the page of its address
      if (message.type === "whole-text") {
        const got = await wholeTextOf(message.url);
        if (!got.text) return { error: got.error };
        const sent = await request("POST", "/api/capture", { url: message.url, html: got.text });
        return sent.ok ? { parts: sent.data?.parts || [] } : { error: sent.error };
      }
      return undefined;
    },
    onMessage: { addListener: (listener) => listeners.push(listener) },
  },
};

/**
 * The blocks filled late (lateBlocks) of the source that wants the page; null — none wants it. The
 * addresses are asked for every address the page goes to.
 */
async function wanted(url) {
  const answer = await request("GET", "/api/capture/patterns");
  if (!answer.ok) return null;
  const source = answer.data.find((p) => p.patterns.some((re) => new RegExp(`^(?:${re})$`).test(url)));
  return source ? (source.lateBlocks ?? []) : null;
}

/** page.css, once: marked apart from page.js's own elements, which it clears on every drawing. */
function addStyle() {
  if (document.querySelector("style[data-r4m-style]")) return;
  const style = document.createElement("style");
  style.setAttribute("data-r4m-style", "");
  style.textContent = R4M_CSS;
  (document.head || document.documentElement).appendChild(style);
}

/** A wanted page is sent as it grows, and the work is shown on it. */
async function start(url) {
  const late = await wanted(url);
  if (!late || url !== location.href) return;
  addStyle();
  watchPage(late);
  runPage();
}

// A reader can turn to another chapter without loading a page. Older Safari has no
// Navigation API and a userscript cannot intercept the site's own history calls.
let address;
function checkAddress() {
  if (location.href === address) return;
  address = location.href;
  start(address);
}

if (window.navigation) {
  window.navigation.addEventListener("currententrychange", checkAddress);
} else {
  let timer;
  const followAddress = () => {
    clearInterval(timer);
    if (document.hidden) return;
    checkAddress();
    timer = setInterval(checkAddress, 1000);
  };
  document.addEventListener("visibilitychange", followAddress);
  followAddress();
}
checkAddress();
