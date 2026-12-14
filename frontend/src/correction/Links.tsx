import { useEffect, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { CheckIcon, ExternalLinkIcon, Link2Icon, Loader2Icon, SearchIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, refKey, sameItem, unwrap, type ContentTypeInfo, type ItemPage, type ItemRef, type ItemSummary } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Input } from "@/components/ui/input";
import { sourceShort, sourceTitle } from "@/i18n/label";
import { readVersions } from "@/item/pageVersions";
import { useCalmUpdates } from "@/lib/useCalmUpdates";
import { cn } from "@/lib/utils";
import type { Corrections } from "./useCorrections";

const FOUND = 8;

/** A line pasted from a site's address bar: the items at that address, not a search by words. */
const isAddress = (line: string) => /^https?:\/\//.test(line);

/** A work found: a card of the list (by words, its work known) or an item at an address. */
type Found = ItemRef & { title: string; url?: string; work?: string };

/** Two rows alike: shown as they are, nothing moving. */
const sameRow = (a: Found, b: Found) => a.title === b.title && a.url === b.url;

/**
 * THE SAME WORK FOUND BY HAND, what the search of the duplicates did not offer ([WorkDuplicates] beside it): a
 * line of words searched as the list searches it (listItems — by words and by meaning, then reranked), every
 * work of the type, graded or not; or the address of its page pasted from a site, the items there. Each found
 * picked by a click — "one work". The versions of a search come as it makes them and are shown calmly
 * ([useCalmUpdates], docs/ui.md 1). The work itself is not among them.
 */
export function WorkSearch({ type, summary, corrections }: { type: ContentTypeInfo; summary: ItemSummary; corrections: Corrections }) {
  const { t } = useTranslation("correction");
  const [input, setInput] = useState("");
  const [search, setSearch] = useState("");
  useEffect(() => {
    const timer = setTimeout(() => setSearch(input.trim()), 300);
    return () => clearTimeout(timer);
  }, [input]);
  const address = isAddress(search);

  const byAddress = useQuery({
    queryKey: ["link-lookup", type.id, search],
    enabled: address,
    queryFn: async () => unwrap(await api.GET("/api/types/{type}/lookup", { params: { path: { type: type.id }, query: { address: search } } })),
  });
  // The early versions of the search of [line], shown till its last comes
  const [early, setEarly] = useState<{ line: string; page: ItemPage }>();
  const byWords = useQuery({
    queryKey: ["work-search", type.id, search],
    enabled: search !== "" && !address,
    // A line searched for is stemmed as the language of the interface: read again in another (#84)
    meta: { worded: true },
    queryFn: async ({ signal }) =>
      (await readVersions(type.id, { view: "ALL", search, offset: 0, limit: FOUND + 1 }, signal, (page) => setEarly({ line: search, page }))) ?? null,
  });
  const page = byWords.data ?? (early?.line === search ? early.page : undefined);
  const found = address ? byAddress : byWords;
  const items: Found[] | undefined = address ? byAddress.data : search === "" ? undefined : page?.items;
  const fromIndex = items?.filter((s) => s.work !== summary.work && !sameItem(s, summary)).slice(0, FOUND);
  // The addresses of the works the search ended with: a card of the index has none, its sites' databases tell it
  const ended = address ? undefined : byWords.data?.items && fromIndex;
  const addresses = useQuery({
    queryKey: ["work-search-cards", type.id, ended?.map(refKey)],
    enabled: !!ended?.length,
    queryFn: async () => {
      const items = (ended ?? []).map((s) => ({ source: s.source, item: s.item }));
      const cards = unwrap(await api.POST("/api/types/{type}/items/cards", { params: { path: { type: type.id } }, body: { items } }));
      return new Map(cards.map((c) => [refKey(c), c.url]));
    },
  });
  const candidates = fromIndex?.map((s) => (s.url || !addresses.data?.get(refKey(s)) ? s : { ...s, url: addresses.data.get(refKey(s)) }));
  const calm = useCalmUpdates<Found>(candidates, refKey, sameRow);
  const shown = calm.shown ?? [];
  const refining = !address && found.isFetching;
  const linked = (s: ItemRef) => (summary.linked ?? []).some((l) => sameItem(l, s));

  return (
    // biome-ignore lint/a11y/noStaticElementInteractions: not a control itself; it only keeps the keys typed in its search from reaching the screen around it
    <div className="mt-2 flex flex-col gap-2 rounded-lg border border-dashed p-2" onKeyDown={(e) => e.stopPropagation()}>
      <div className="relative">
        <SearchIcon className="pointer-events-none absolute top-1/2 left-2.5 size-4 -translate-y-1/2 text-muted-foreground" />
        <Input value={input} onChange={(e) => setInput(e.target.value)} placeholder={t("WorkSearch.placeholder")} className="h-8 pl-8 pr-8" type="search" />
        {(refining || calm.locked) && <Loader2Icon className="absolute top-1/2 right-2.5 size-4 -translate-y-1/2 animate-spin text-muted-foreground" />}
      </div>
      {found.isSuccess && !found.isFetching && candidates?.length === 0 && (
        <div className="text-xs text-muted-foreground">{t(address ? "WorkSearch.nothingAtAddress" : "WorkSearch.nothingFound")}</div>
      )}
      <ul className={cn("flex flex-col gap-1", calm.locked && "pointer-events-none")} aria-busy={calm.locked || refining}>
        {shown.map((s) => (
          <li key={refKey(s)} ref={calm.rowRef(refKey(s))} className="flex items-center gap-1">
            <AsyncButton
              variant="ghost"
              className="h-auto min-w-0 flex-1 justify-start gap-2 px-1 py-1 text-left font-normal"
              onClick={() => corrections.link(s)}
              disabled={linked(s) || calm.locked}
              title={linked(s) ? t("WorkSearch.alreadyLinkedHint") : t("WorkSearch.linkHint")}
              icon={linked(s) ? <CheckIcon /> : <Link2Icon />}
            >
              <span className="flex min-w-0 flex-1 flex-col">
                <span className="truncate text-sm">{s.title}</span>
                <span className="truncate text-xs text-muted-foreground" title={sourceTitle(s.source)}>
                  {sourceShort(s.source)}
                  {linked(s) && ` · ${t("WorkSearch.alreadyLinked")}`}
                </span>
              </span>
            </AsyncButton>
            {s.url && (
              <a href={s.url} target="_blank" rel="noreferrer" className="shrink-0 p-1 text-muted-foreground hover:text-foreground" title={t("WorkSearch.sitePage")}>
                <ExternalLinkIcon className="size-3.5" />
              </a>
            )}
          </li>
        ))}
      </ul>
    </div>
  );
}
