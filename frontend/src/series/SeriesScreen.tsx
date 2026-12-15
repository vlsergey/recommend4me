import { Fragment, useState } from "react";
import { keepPreviousData, type UseQueryResult, useQueryClient } from "@tanstack/react-query";
import { EyeOffIcon, HistoryIcon, LibraryIcon, Loader2Icon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, unwrap, type ContentTypeInfo, type SeriesPage } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Refreshable } from "@/components/Refreshable";
import { Input } from "@/components/ui/input";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { sourceShort, sourceTitle } from "@/i18n/label";
import { useCalmUpdates } from "@/lib/useCalmUpdates";
import { usePref } from "@/lib/usePref";
import { useSettled } from "@/lib/useSettled";
import { cn } from "@/lib/utils";
import { seriesHref, seriesListKey } from "./seriesHash";

/** How many series a page shows, and how many more each "more" adds. */
const PAGE = 50;


/** Of a filter of a site or of the user's word: whatever, with it, without it. */
type Has = "any" | "yes" | "no";

const HAS: Has[] = ["any", "yes", "no"];

/** The filter of the user's word among the filters of the sites. */
const SAID = "said";

/** The filter of a page of a site to be visited — never read, or read before a work of it was met elsewhere. */
const TO_VISIT = "toVisit";

/** The choices of how many sites a series is of at least, or has works of their own on: 0, every one. */
const MIN_SITES = [0, 1, 2, 3, 4];

/** The filters of how many sites at least, each with its key in the browser and the words of its name and its hint. */
const MIN_OF = [
  { key: "minSites", name: "SeriesScreen.minSites", hint: "SeriesScreen.minSitesHint" },
  { key: "minAloneSites", name: "SeriesScreen.minAloneSites", hint: "SeriesScreen.minAloneSitesHint" },
] as const;

/** The filters after those of the sites, each with the words of its name and its hint. */
const OWN: Record<string, readonly ["SeriesScreen.said" | "SeriesScreen.toVisit", "SeriesScreen.saidHint" | "SeriesScreen.toVisitHint"]> = {
  [SAID]: ["SeriesScreen.said", "SeriesScreen.saidHint"],
  [TO_VISIT]: ["SeriesScreen.toVisit", "SeriesScreen.toVisitHint"],
};

/**
 * THE SCREEN OF THE NORMALIZED SERIES of a content type: every series of every site and the works the
 * user said to be one series, made one by the works they share — the most works first, found by a
 * title. A series opens in a window of its own ([SeriesDialog][./SeriesDialog]), with what every site
 * says of it and its works in order.
 */
export function SeriesScreen({ type }: { type: ContentTypeInfo }) {
  const { t } = useTranslation("series");
  const [typed, setTyped] = useState("");
  const search = useSettled(typed.trim());
  const [limit, setLimit] = useState(PAGE);
  // Another search: from the first page again
  const [searched, setSearched] = useState(search);
  if (searched !== search) {
    setSearched(search);
    setLimit(PAGE);
  }
  // Of every site with series and of the user's word: whatever by default, kept in the browser by the type
  const [has, setHas] = usePref<Record<string, Has>>(`series.has.${type.id}`, {});
  const sites = type.sources.filter((s) => s.facets.some((f) => f.role === "SERIES")).map((s) => s.id);
  const of = (key: string): Has => has[key] ?? "any";
  // How many sites a series is of at least, and has works of their own on — no other site having them —, kept in the
  // browser by the type
  const [minSites, setMinSites] = usePref<number>(`series.minSites.${type.id}`, 0);
  const [minAloneSites, setMinAloneSites] = usePref<number>(`series.minAloneSites.${type.id}`, 0);
  const mins = { minSites: [minSites, setMinSites], minAloneSites: [minAloneSites, setMinAloneSites] } as const;
  const filter = {
    with: sites.filter((s) => of(s) === "yes"),
    without: sites.filter((s) => of(s) === "no"),
    said: of(SAID) === "any" ? undefined : of(SAID) === "yes",
    toVisit: of(TO_VISIT) === "any" ? undefined : of(TO_VISIT) === "yes",
    minSites: minSites || undefined,
    minAloneSites: minAloneSites || undefined,
  };
  const queryClient = useQueryClient();
  const listOf = (count: number) => ({
    queryKey: [...seriesListKey(type.id), search, filter, count],
    queryFn: async () =>
      unwrap(
        await api.GET("/api/types/{type}/series", {
          params: { path: { type: type.id }, query: { search: search || undefined, ...filter, offset: 0, limit: count } },
        }),
      ),
  });
  // The rows shown stay while more of them are read
  return (
    <Refreshable id="series" read={{ ...listOf(limit), placeholderData: keepPreviousData }}>
      {(list, controls) => (
        <div className="mx-auto flex max-w-6xl flex-col gap-4 px-4 py-4">
          <header className="flex flex-col gap-1">
            <h1 className="flex items-center gap-2 text-xl font-semibold">
              <LibraryIcon className="size-5" /> {t("SeriesScreen.title")}
            </h1>
            <p className="text-sm text-muted-foreground">{t("SeriesScreen.description")}</p>
          </header>
          <div className="flex flex-wrap items-center gap-2">
            <Input value={typed} onChange={(e) => setTyped(e.target.value)} placeholder={t("SeriesScreen.search")} aria-label={t("SeriesScreen.search")} className="max-w-xs" />
            {list.data && <span className="text-sm text-muted-foreground tabular-nums">{t("SeriesScreen.total", { count: list.data.total })}</span>}
            <span className="ml-auto">{controls}</span>
          </div>
          <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
            {[...sites, SAID, TO_VISIT].map((key) => (
              <div key={key} className="flex items-center gap-1.5 text-sm">
                <span className="text-muted-foreground" title={OWN[key] ? t(OWN[key][1]) : sourceTitle(key)}>
                  {OWN[key] ? t(OWN[key][0]) : sourceShort(key)}
                </span>
                <Tabs
                  value={of(key)}
                  onValueChange={(v) => {
                    setHas({ ...has, [key]: v as Has });
                    setLimit(PAGE);
                  }}
                >
                  <TabsList>
                    {HAS.map((h) => (
                      <TabsTrigger key={h} value={h}>
                        {t(`SeriesScreen.has.${h}`)}
                      </TabsTrigger>
                    ))}
                  </TabsList>
                </Tabs>
              </div>
            ))}
            {MIN_OF.map(({ key, name, hint }) => {
              const [value, set] = mins[key];
              return (
                <div key={key} className="flex items-center gap-1.5 text-sm">
                  <span className="text-muted-foreground" title={t(hint)}>
                    {t(name)}
                  </span>
                  <Tabs
                    value={String(value)}
                    onValueChange={(v) => {
                      set(Number(v));
                      setLimit(PAGE);
                    }}
                  >
                    <TabsList>
                      {MIN_SITES.map((n) => (
                        <TabsTrigger key={n} value={String(n)}>
                          {n}+
                        </TabsTrigger>
                      ))}
                    </TabsList>
                  </Tabs>
                </div>
              );
            })}
          </div>
          <SeriesRows
            type={type}
            list={list}
            more={async () => {
              // Read by its own press: busy while it is, the list shown once it is there
              await queryClient.fetchQuery(listOf(limit + PAGE));
              setLimit(limit + PAGE);
            }}
          />
        </div>
      )}
    </Refreshable>
  );
}

/** The series as read, shown calmly ([useCalmUpdates]), a page more on asking. */
function SeriesRows({ type, list, more }: { type: ContentTypeInfo; list: UseQueryResult<SeriesPage>; more: () => Promise<void> }) {
  const { t } = useTranslation("series");
  const data = list.data;
  const calm = useCalmUpdates(data?.series, (s) => String(s.id), (a, b) => JSON.stringify(a) === JSON.stringify(b));
  const rows = calm.shown ?? [];
  return (
    <>
      {calm.locked && <Loader2Icon className="size-4 animate-spin text-muted-foreground" />}
      {list.isLoading && <p className="text-sm text-muted-foreground">{t("SeriesScreen.loading")}</p>}
      {list.isError && <p className="text-sm text-destructive">{t("SeriesScreen.failed", { error: list.error.message })}</p>}
      {data && rows.length === 0 && <p className="text-sm text-muted-foreground">{t("SeriesScreen.none")}</p>}
      {rows.length > 0 && (
        <ul className={cn("flex flex-col divide-y rounded-lg border", calm.locked && "pointer-events-none")} aria-busy={calm.locked}>
          {rows.map((s) => (
            <li key={s.id} ref={calm.rowRef(String(s.id))} className="flex flex-wrap items-baseline gap-x-3 gap-y-0.5 px-3 py-1.5">
              <a href={seriesHref(type.id, s.id)} className="min-w-0 truncate font-medium underline-offset-2 hover:underline" title={t("SeriesScreen.openHint")}>
                {s.title}
              </a>
              {s.sites.map((site) => {
                const state = !site.seen ? t("Series.notSeen") : site.stale ? t("Series.stale") : null;
                const inner = (
                  <>
                    {/* A series whose page on the site was never opened: known by the works naming it alone */}
                    {!site.seen && <EyeOffIcon className="size-3 self-center" aria-label={t("Series.notSeen")} />}
                    {/* Read before a work of it was met elsewhere: the page did not list it */}
                    {site.stale && <HistoryIcon className="size-3 self-center" aria-label={t("Series.stale")} />}
                    {sourceShort(site.source)}
                    {site.title !== s.title && `: ${site.title}`}
                  </>
                );
                const title = `${sourceTitle(site.source)}${state ? ` — ${state}` : ""}${site.url ? ` — ${t("SeriesScreen.onSite")}` : ""}`;
                const look = "inline-flex items-baseline gap-1 text-xs text-muted-foreground";
                return (
                  <Fragment key={`${site.source}/${site.key}`}>
                    {/* The series' page on the site, to be visited from here */}
                    {site.url ? (
                      <a href={site.url} target="_blank" rel="noreferrer" className={`${look} underline-offset-2 hover:text-foreground hover:underline`} title={title}>
                        {inner}
                      </a>
                    ) : (
                      <span className={look} title={title}>
                        {inner}
                      </span>
                    )}
                    {/* Its works the other sites have not, of its works: where a work of the series waits to be found */}
                    <span className="-ml-2 text-xs text-muted-foreground tabular-nums" title={t("SeriesScreen.aloneHint", { alone: site.alone, works: site.works })}>
                      ({site.alone}/{site.works})
                    </span>
                  </Fragment>
                );
              })}
              {s.said && (
                <span className="rounded bg-muted px-1 text-xs text-muted-foreground" title={t("SeriesScreen.saidHint")}>
                  {t("SeriesScreen.said")}
                </span>
              )}
              <span className="ml-auto text-xs text-muted-foreground tabular-nums">{t("Series.works", { count: s.works })}</span>
            </li>
          ))}
        </ul>
      )}
      {data && data.total > rows.length && (
        <AsyncButton
          variant="outline"
          size="sm"
          className="self-start"
          disabled={calm.locked}
          onClick={more}
        >
          {t("SeriesScreen.more", { count: Math.min(PAGE, data.total - rows.length) })}
        </AsyncButton>
      )}
    </>
  );
}
