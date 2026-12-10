import { useEffect, useId, useRef, useState } from "react";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { PlusIcon, XIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, unwrap, type FacetValueUse, type SourceInfo } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { label, valueName } from "@/i18n/label";
import type { Corrections } from "./useCorrections";

/** How many values of a facet the line of a new value offers. */
const OFFERED = 30;

/**
 * Adding a value: the facet from the source's facets, the value typed — the facet's values the
 * site or the user gave are offered as it is typed and one picked is taken with its key; a new
 * one is sent by its name alone, and the backend makes its key. Of a facet of tags no tag of the
 * name typed, the entries of the catalogues are offered after the tags, each marked new: picked,
 * the tag is made of the entry. Of one facet alone, no choice of it; with [onClose], closed by its
 * ✕ or Escape. With [word], a site's word it is opened by: typed, but not the user's typing, so
 * it adds only what it finds till the user changes it. A tag of a universe none of the work's [universes] is said so
 * beside its name, and one added is shown in its group at once.
 */
export function AddFacetValue({
  source,
  tags,
  corrections,
  word = "",
  universes,
  onClose,
}: {
  source: SourceInfo;
  /** Its facet is of tags: a tag answered on by its number, an entry or a name. */
  tags: boolean;
  corrections: Corrections;
  word?: string;
  universes: string[];
  onClose?: () => void;
}) {
  const { t } = useTranslation("correction");
  /** Of a tag of universes none of which the work is of, those universes told; else nothing. */
  const otherUniverse = (v: FacetValueUse) => {
    const its = v.tagUniverses ?? [];
    return its.length > 0 && !its.some((u) => universes.includes(u.value)) ? t("AddFacetValue.ofUniverse", { name: its.map((u) => u.name).join(", ") }) : undefined;
  };
  /** Of a tag found, its group and universes, to show it in its group once kept. */
  const sortOf = (v: FacetValueUse) => ({ group: v.group, tagUniverses: v.tagUniverses?.map((u) => u.value) });
  const facets = source.facets;
  const [facetKey, setFacetKey] = useState(facets[0]?.key ?? "");
  const [name, setName] = useState(word);
  const [query, setQuery] = useState(word);
  useEffect(() => {
    const timer = setTimeout(() => setQuery(name.trim()), 250);
    return () => clearTimeout(timer);
  }, [name]);
  const listId = useId();
  const facet = facets.find((f) => f.key === facetKey) ?? facets[0];
  const known = useQuery({
    queryKey: ["facet-values", source.id, facet?.key, query],
    enabled: facet !== undefined,
    // Run only with a facet ([enabled]): no facet reads none
    queryFn: async () =>
      facet
        ? unwrap(
            await api.GET("/api/sources/{source}/facets/{facet}/values", {
              params: { path: { source: source.id, facet: facet.key }, query: { query: query || undefined, limit: OFFERED } },
            }),
          )
        : [],
    // The offers do not blink away at every letter
    placeholderData: keepPreviousData,
  });
  // Enter presses the button of adding: busy, and its failure shown, as when pressed
  const addButton = useRef<HTMLButtonElement>(null);
  if (!facet) return null;
  const values = known.data ?? [];
  const typed = name.trim();
  // The values kept from another facet only stand in while its own come: never taken by key
  // Found by the name shown as well as by the data's own: of a value of the application's, they differ
  const existing = known.isPlaceholderData
    ? undefined
    : values.find((v) => [v.name, valueName(v)].some((n) => n.toLowerCase() === typed.toLowerCase()));
  const isNew = typed !== "" && query === typed && known.isSuccess && !known.isPlaceholderData && !known.isFetching && !existing;
  const asTyped = word === "" || name !== word;

  /** The value [v] found — or, of none, the one of the name typed — added: a tag by its number, an entry or its name. */
  const added = (v: FacetValueUse | undefined) =>
    tags
      ? corrections.answerTag(v?.entry ? { entry: v.entry } : v?.tag !== undefined ? { tag: v.tag } : { name: v?.name ?? typed }, true, v && sortOf(v))
      : v?.universe !== undefined
        ? corrections.answerUniverse(v.universe, true)
        : corrections.setFacet(facet.key, v ? { key: v.key } : { name: typed }, true);
  const add = async () => {
    await added(existing);
    setName("");
  };

  return (
    // biome-ignore lint/a11y/noStaticElementInteractions: not a control itself; it only keeps the keys typed in its fields from reaching the screen around it
    <div className="mt-1 flex flex-col gap-2 rounded-lg border border-dashed p-2" onKeyDown={(e) => e.stopPropagation()}>
      <div className="flex items-center justify-between text-xs text-muted-foreground">
        {facets.length === 1 ? t("AddFacetValue.headingOf", { facet: label(facet.labelKey) }) : t("AddFacetValue.heading")}
        {onClose && (
          <Button variant="ghost" size="icon-xs" onClick={onClose} title={t("AddFacetValue.close")}>
            <XIcon />
          </Button>
        )}
      </div>
      {facets.length > 1 && (
        <select
          value={facet.key}
          onChange={(e) => setFacetKey(e.target.value)}
          className="h-8 rounded-lg border border-input bg-transparent px-2 text-sm outline-none focus-visible:border-ring dark:bg-input/30"
        >
          {facets.map((f) => (
            <option key={f.key} value={f.key}>
              {label(f.labelKey)}
            </option>
          ))}
        </select>
      )}
      <div className="flex gap-1">
        <Input
          autoFocus={onClose !== undefined}
          value={name}
          onChange={(e) => setName(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === "Enter") addButton.current?.click();
            if (e.key === "Escape") onClose?.();
          }}
          list={listId}
          placeholder={t("AddFacetValue.placeholder")}
          className="h-8"
        />
        <datalist id={listId}>
          {values.map((v) => (
            // An entry of a catalogue no tag is bound to: a new tag, told so beside its name
            // A tag of a universe none of the work's: that universe told beside its name
            <option
              key={v.key}
              value={valueName(v)}
              label={(v.entry ? [t("AddFacetValue.newTag"), v.entry.description] : [otherUniverse(v)]).filter(Boolean).join(" · ") || undefined}
            />
          ))}
        </datalist>
        <AsyncButton ref={addButton} size="icon" variant="outline" onClick={add} disabled={!typed || (!existing && !asTyped)} title={existing ? t("AddFacetValue.add") : t("AddFacetValue.addNew")} icon={<PlusIcon />} />
      </div>
      {/* The values of the facet the word finds, to pick by a press: a datalist opens only as one types */}
      {word !== "" && !asTyped && values.length > 0 && (
        <div className="flex flex-wrap gap-1">
          {values.map((v) => (
            <AsyncButton
              key={v.key}
              size="xs"
              variant="outline"
              className="h-auto whitespace-normal"
              onClick={() => added(v).then(onClose)}
            >
              {valueName(v)}
              {otherUniverse(v) && <span className="text-muted-foreground">· {otherUniverse(v)}</span>}
            </AsyncButton>
          ))}
        </div>
      )}
      {isNew && asTyped && <div className="text-xs text-muted-foreground">{t("AddFacetValue.newValue")}</div>}
      {existing && otherUniverse(existing) && (
        <div className="text-xs text-muted-foreground" title={t("AddFacetValue.ofUniverseTitle")}>
          {otherUniverse(existing)}
        </div>
      )}
      {existing?.entry && (
        <div className="text-xs text-muted-foreground">
          {t("AddFacetValue.newOfEntry")}{" "}
          {existing.entry.url && (
            <a href={existing.entry.url} target="_blank" rel="noreferrer" className="underline-offset-2 hover:underline">
              {existing.entry.description ?? existing.entry.entry}
            </a>
          )}
        </div>
      )}
    </div>
  );
}
