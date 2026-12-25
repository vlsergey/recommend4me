/*
 * WHAT A WANTED PAGE SENDS: shared by the Firefox extension (its background script puts the
 * function into the page) and the userscript for Safari (which runs it in the page itself).
 */

/**
 * The page as it is sent: without what page.js put into it (every element marked data-r4m, its
 * classes on the page's own elements), and without the page's scripts and the tokens of the user's
 * session on the site — a CSRF meta, the hidden token of a form. The parsers read none of these, and
 * a sent page is kept for good, in every backup too.
 */
function pageHtml() {
  const copy = document.documentElement.cloneNode(true);
  copy.querySelectorAll("[data-r4m], [data-r4m-style]").forEach((e) => {
    e.remove();
  });
  copy
    .querySelectorAll(".r4m-removed, .r4m-doubted, .r4m-marked")
    .forEach((e) => {
      e.classList.remove("r4m-removed", "r4m-doubted", "r4m-marked");
    });
  copy
    .querySelectorAll('script, meta[name*="csrf" i], meta[name*="token" i], input[name*="csrf" i], input[name*="token" i]')
    .forEach((e) => {
      e.remove();
    });
  return copy.outerHTML;
}

/**
 * Sends the page's DOM ([pageHtml]) now and whenever it grows, for a minute: browser.runtime.sendMessage with
 * {type: "capture"} — the background script of the extension, or the userscript's stand-in for it.
 * What page.js puts into the page is not counted as growth either. A block of [late] — the selectors
 * of the blocks the site fills after the page (its source's lateBlocks) — filled sends it again
 * however little it grew.
 */
// biome-ignore lint/correctness/noUnusedVariables: called by background.js (put into the page after this file) and by userscript.js
function watchPage(late = []) {
  const address = location.href;
  window.__recommend4meAddress = address;
  // A watch of the page before its address changed: stopped, else every growth would be sent once by each
  const before = window.__recommend4meWatch;
  if (before) {
    before.observer.disconnect();
    clearTimeout(before.timer);
    clearTimeout(before.stop);
  }
  const QUIET = 2500;
  const LIMIT = 60 * 1000;
  const started = Date.now();
  let lastLength = 0;
  let filled = 0;
  const ours = (node) => node.nodeType === 1 && (node.hasAttribute("data-r4m") || node.closest("[data-r4m]"));
  const lateFilled = () =>
    late.filter((selector) => {
      const block = document.querySelector(selector);
      return block && [...block.children].some((child) => !child.hasAttribute("data-r4m"));
    }).length;
  const send = () => {
    if (address !== location.href) return;
    const html = pageHtml();
    const nowFilled = lateFilled();
    // Grown by less than a hundredth and no late block filled: a counter ticked, nothing new to read
    if (nowFilled <= filled && Math.abs(html.length - lastLength) < lastLength / 100) return;
    filled = nowFilled;
    lastLength = html.length;
    browser.runtime.sendMessage({ type: "capture", url: location.href, html });
  };
  send();
  const observer = new MutationObserver((mutations) => {
    const theirs = mutations.some((m) => {
      const target = m.target.nodeType === 1 ? m.target : m.target.parentElement;
      if (target && ours(target)) return false;
      if (m.type !== "childList") return true;
      return [...m.addedNodes, ...m.removedNodes].some((n) => !(n.nodeType === 1 && n.hasAttribute("data-r4m")));
    });
    if (!theirs) return;
    if (Date.now() - started > LIMIT) {
      observer.disconnect();
      return;
    }
    clearTimeout(watch.timer);
    watch.timer = setTimeout(send, QUIET);
  });
  const watch = { observer, timer: null, stop: setTimeout(() => observer.disconnect(), LIMIT) };
  window.__recommend4meWatch = watch;
  observer.observe(document.documentElement, { childList: true, subtree: true, characterData: true });
}

/**
 * The whole text of a work as the site gives it at [url] (the application's PageView.wholeText): asked by the page's
 * own fetch — the user's login on the site —, a zip opened and its first file taken, decoded by the encoding an XML
 * declaration names (UTF-8 else). Answers {text} or {error}: the HTTP status, or what failed.
 */
// biome-ignore lint/correctness/noUnusedVariables: called by background.js (put into the page after this file) and by userscript.js
async function wholeTextOf(url) {
  try {
    const response = await fetch(url, { credentials: "include" });
    if (!response.ok) return { error: `HTTP ${response.status}` };
    let bytes = new Uint8Array(await response.arrayBuffer());
    // A zip: "PK", its first file's local header
    if (bytes[0] === 0x50 && bytes[1] === 0x4b) bytes = await firstOfZip(bytes);
    const head = new TextDecoder("latin1").decode(bytes.subarray(0, 200));
    const encoding = /<\?xml[^>]*encoding=["']([\w-]+)["']/i.exec(head)?.[1] || "utf-8";
    return { text: new TextDecoder(encoding).decode(bytes) };
  } catch (e) {
    return { error: String(e.message || e) };
  }
}

/** The first file of the zip [zip], stored or deflated; its size read of the central directory when the header has none. */
async function firstOfZip(zip) {
  const view = new DataView(zip.buffer, zip.byteOffset, zip.byteLength);
  const flags = view.getUint16(6, true);
  const method = view.getUint16(8, true);
  let size = view.getUint32(18, true);
  const start = 30 + view.getUint16(26, true) + view.getUint16(28, true);
  // Bit 3: the sizes follow the data; the central directory's first entry has them
  if (flags & 8) {
    let end = zip.byteLength - 22;
    while (end > 0 && view.getUint32(end, true) !== 0x06054b50) end--;
    size = view.getUint32(view.getUint32(end + 16, true) + 20, true);
  }
  const data = zip.subarray(start, start + size);
  if (method === 0) return data;
  const stream = new Blob([data]).stream().pipeThrough(new DecompressionStream("deflate-raw"));
  return new Uint8Array(await new Response(stream).arrayBuffer());
}
