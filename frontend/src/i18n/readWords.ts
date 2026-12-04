import type { BackendModule, ReadCallback } from "i18next";
import { isLocale } from "./locales";
import { isOwnNamespace, WORDS } from "./resources";

/**
 * THE WORDS OF THE INTERFACE, read as it comes to speak a language (#83):
 * - the application's own namespaces from the part of the code of that language (`words.<language>.ts`), read once
 *   for all of them — no language the user does not read is loaded;
 * - a plugin's — a source's, a scorer's, a catalogue's words, the namespace of its id — from the server, laid out by
 *   the application as `/i18n/<id>/<language>.json`, as the interface needs them (`usePluginNamespaces`).
 * Once read, every namespace is read again in each language the user switches to before the interface speaks it:
 * i18next loads every namespace it was asked for when the language changes.
 */
export const readWords: BackendModule = {
  type: "backend",
  init() {},
  read(language: string, namespace: string, callback: ReadCallback) {
    if (isOwnNamespace(namespace)) {
      // A language the interface has no words of: its keys are shown, the fallback's words read for them
      if (!isLocale(language)) return callback(null, {});
      WORDS[language]()
        .then((words) => callback(null, words.default[namespace]))
        .catch((error: unknown) => callback(error instanceof Error ? error : new Error(String(error)), false));
      return;
    }
    fetch(`/i18n/${encodeURIComponent(namespace)}/${encodeURIComponent(language)}.json`)
      .then(async (response) => {
        // A plugin without words in the language: its keys are shown as they are
        if (response.status === 404) return callback(null, {});
        if (!response.ok) return callback(new Error(`HTTP ${response.status}`), false);
        callback(null, await response.json());
      })
      .catch((error: unknown) => callback(error instanceof Error ? error : new Error(String(error)), false));
  },
};
