import { useEffect, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { CheckIcon, ExternalLinkIcon, Link2Icon, LinkIcon, Loader2Icon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, refKey, sameItem, unwrap, type ContentTypeInfo, type ItemRef, type ItemSummary } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Input } from "@/components/ui/input";
import { sourceShort, sourceTitle } from "@/i18n/label";
import type { Corrections } from "./useCorrections";

const FOUND = 8;

/**
 * The same work on another site or twice on one BY THE ADDRESS OF ITS PAGE, pasted from the site: the
 * items there, each by itself, picked by a click — what the search of the duplicates did not offer
 * ([WorkDuplicates] beside it). Never by a piece of the title: that read every item of a source at
 * every keystroke (2026-11-30).
 */
export function LinkSearch({ type, summary, corrections }: { type: ContentTypeInfo; summary: ItemSummary; corrections: Corrections }) {
  const { t } = useTranslation("correction");
  const [input, setInput] = useState("");
  const [search, setSearch] = useState("");
  useEffect(() => {
    const timer = setTimeout(() => setSearch(input.trim()), 300);
    return () => clearTimeout(timer);
  }, [input]);

  const found = useQuery({
    queryKey: ["link-lookup", type.id, search],
    // An address alone: what is no address is asked of no one
    enabled: /^https?:\/\//.test(search),
    queryFn: async () => unwrap(await api.GET("/api/types/{type}/lookup", { params: { path: { type: type.id }, query: { address: search } } })),
  });
  const candidates = (found.data ?? []).filter((s) => !sameItem(s, summary)).slice(0, FOUND);
  const linked = (s: ItemRef) => (summary.linked ?? []).some((l) => sameItem(l, s));

  return (
    // biome-ignore lint/a11y/noStaticElementInteractions: not a control itself; it only keeps the keys typed in its search from reaching the screen around it
    <div className="mt-2 flex flex-col gap-2 rounded-lg border border-dashed p-2" onKeyDown={(e) => e.stopPropagation()}>
      <div className="relative">
        <LinkIcon className="pointer-events-none absolute top-1/2 left-2.5 size-4 -translate-y-1/2 text-muted-foreground" />
        <Input
          value={input}
          onChange={(e) => setInput(e.target.value)}
          placeholder={t("LinkSearch.placeholder")}
          className="h-8 pl-8"
          type="url"
        />
      </div>
      {found.isFetching && candidates.length === 0 && (
        <div className="flex justify-center py-2 text-muted-foreground">
          <Loader2Icon className="size-4 animate-spin" />
        </div>
      )}
      {found.isSuccess && !found.isFetching && candidates.length === 0 && <div className="text-xs text-muted-foreground">{t("LinkSearch.nothingFound")}</div>}
      <ul className="flex flex-col gap-1">
        {candidates.map((s) => (
          <li key={refKey(s)} className="flex items-center gap-1">
            <AsyncButton
              variant="ghost"
              className="h-auto min-w-0 flex-1 justify-start gap-2 px-1 py-1 text-left font-normal"
              onClick={() => corrections.link(s)}
              disabled={linked(s)}
              title={linked(s) ? t("LinkSearch.alreadyLinkedHint") : t("LinkSearch.linkHint")}
              icon={linked(s) ? <CheckIcon /> : <Link2Icon />}
            >
              <span className="flex min-w-0 flex-1 flex-col">
                <span className="truncate text-sm">{s.title}</span>
                <span className="truncate text-xs text-muted-foreground" title={sourceTitle(s.source)}>
                  {sourceShort(s.source)}
                  {linked(s) && ` · ${t("LinkSearch.alreadyLinked")}`}
                </span>
              </span>
            </AsyncButton>
            <a href={s.url} target="_blank" rel="noreferrer" className="shrink-0 p-1 text-muted-foreground hover:text-foreground" title={t("LinkSearch.sitePage")}>
              <ExternalLinkIcon className="size-3.5" />
            </a>
          </li>
        ))}
      </ul>
    </div>
  );
}
