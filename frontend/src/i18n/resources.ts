import type { Locale, PluralForm, PluralForms } from "./locales";
import type en from "./words.en";
import type ru from "./words.ru";
import type sr from "./words.sr";

/*
 * THE TRANSLATIONS, ONE NAMESPACE A SECTION OF THE APPLICATION: the files of a section's words lie
 * beside its code, `<section>-i18n.<language>.json`; the words shared by every section are the
 * namespace "common"; the application's words the server sends by their keys — "standard:facet.status"
 * — are the namespace "standard". Keys are flat — "Component.purpose" — and a word of a count has a key of every
 * plural form of its language: "works_one", "works_few", "works_many", "works_other" in Russian.
 *
 * The words of a language are a part of the code of their own (`words.<language>.ts`), read as the interface comes to
 * speak it (#83): no language the user does not read is loaded. The English are the shape of the keys
 * (`i18next.d.ts`); every other language is checked against them here, by the compiler, of the types alone: the same
 * namespaces, the same keys, no more and no fewer, and every word of a count in each plural form of that language.
 */

type Keys<T> = Extract<keyof T, string>;

/** The words of a count, by the English "…_other" key. */
type Counted<En> = Keys<En> extends infer K ? (K extends `${infer Base}_other` ? Base : never) : never;

/** The keys a language must have: every key of the English, a word of a count in each of the language's plural forms. */
type Expected<En, Forms extends PluralForm> = Exclude<Keys<En>, `${Counted<En>}_${PluralForm}`> | `${Counted<En>}_${Forms}`;

/** True when [T] has exactly the [Wanted] keys; else the keys missing and extra, named in the compiler's error. */
type Exactly<Wanted extends string, T> = [Exclude<Wanted, Keys<T>>, Exclude<Keys<T>, Wanted>] extends [never, never]
  ? true
  : { missingKeys: Exclude<Wanted, Keys<T>>; extraKeys: Exclude<Keys<T>, Wanted> };

/** Of every namespace of the English, whether the language [L] has it exactly, in the plural forms [Forms]. */
type Translated<L, Forms extends PluralForm> = {
  [N in keyof typeof en]: N extends keyof L ? Exactly<Expected<(typeof en)[N], Forms>, L[N]> : { missingNamespace: N };
};

/** Compiles only when every one of [T] is true. */
type Checked<T extends Record<string, true>> = T;

/** Every language checked against the English; and the names of the namespaces below, against its namespaces. */
export type Translations = [
  Checked<Translated<typeof ru, PluralForms["ru"]>>,
  Checked<Translated<typeof sr, PluralForms["sr"]>>,
  Checked<{ [N in Namespace]: Exactly<Namespace, typeof en> }>,
];

/** The namespaces of the application's own words: asked of i18next at its start, the language's words read for them. */
export const NAMESPACE_NAMES = [
  "author",
  "background-tasks",
  "capture",
  "common",
  "correction",
  "duplicate",
  "events",
  "facet",
  "item",
  "job",
  "mark",
  "marking",
  "model",
  "number",
  "pairing",
  "part",
  "picture",
  "review",
  "screen",
  "search",
  "series",
  "settings",
  "standard",
  "status",
  "suggestion",
  "tag",
  "tagtext",
  "task",
  "universe",
] as const;

export type Namespace = (typeof NAMESPACE_NAMES)[number];

/** Whether [namespace] is one of the application's own, not a plugin's. */
export function isOwnNamespace(namespace: string): namespace is Namespace {
  return (NAMESPACE_NAMES as readonly string[]).includes(namespace);
}

/** The words of a language, every namespace: a part of the code read as the interface speaks it. */
export const WORDS: Record<Locale, () => Promise<{ default: Record<Namespace, Record<string, string>> }>> = {
  en: () => import("./words.en"),
  ru: () => import("./words.ru"),
  sr: () => import("./words.sr"),
};

/** The shape of the keys, the English: what `t` is checked against. */
export type Resources = typeof en;
