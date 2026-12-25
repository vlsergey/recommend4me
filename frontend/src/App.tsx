import { lazy, Suspense, useCallback, useEffect, useMemo, useRef, useState } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { FilterXIcon, KeyboardIcon, LayoutGridIcon, ListIcon, Loader2Icon, RefreshCcwIcon, SettingsIcon, TelescopeIcon } from "lucide-react";
import type { ContentTypeInfo, ItemView } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { ErrorBoundary } from "@/components/ErrorBoundary";
import { Button } from "@/components/ui/button";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";
import { pluginNamespacesOf, useTypes } from "@/contenttype/types";
import { FacetFilters, isFiltered, NOTHING_HIDDEN, validSelection, type FacetSelection } from "@/facet/FacetFilters";
import { usePluginNamespaces } from "@/i18n/usePluginNamespaces";
import { NumberFilters, validRanges, type NumberRanges } from "@/number/NumberFilters";
import { ItemBoard, type Layout, type ListState } from "@/item/ItemBoard";
import { HashItemDialog } from "@/item/ItemRefDialog";
import { HashSeriesDialog } from "@/series/SeriesDialog";
import { ITEMS } from "@/item/lists";
import { BY_SCORE, validSort, type SortChoice } from "@/item/sort";
import { SortMenu } from "@/item/SortMenu";
import { JobControl } from "@/job/JobControl";
import { useJobs } from "@/job/useJobs";
import { useOpenedOnce } from "@/lib/useOpenedOnce";
import { usePref } from "@/lib/usePref";
import { useModel } from "@/model/useModel";
import { SearchLine } from "@/search/SearchLine";
import { SearchQualityDialog } from "@/search/SearchQualityDialog";
import { SourceFilter } from "@/source/SourceFilter";
import { WorkProgress } from "@/status/WorkProgress";
import { CardLost } from "@/status/CardLost";
import { useTheme } from "@/theme/ThemeToggle";
import { ScreenBar } from "@/screen/ScreenNav";
import { StopDialog, Stopped, stopApplication, stopsWithoutAsking } from "@/screen/StopDialog";
import { replaceScreen, useScreen, type Screen } from "@/screen/screens";
import { UNIVERSE } from "@/universe/fanficFields";

// THE SCREENS AND THE DIALOGS BUT THE LIST, parts of the code of their own read as they are first opened (#83): the
// list of the works is drawn without them. A part that cannot be read fails in its place, caught by its ErrorBoundary
const UniversesScreen = lazy(() => import("@/universe/UniversesScreen").then((m) => ({ default: m.UniversesScreen })));
const PairingsScreen = lazy(() => import("@/pairing/PairingsScreen").then((m) => ({ default: m.PairingsScreen })));
const ModelsScreen = lazy(() => import("@/model/ModelsScreen").then((m) => ({ default: m.ModelsScreen })));
const AuthorsScreen = lazy(() => import("@/author/AuthorsScreen").then((m) => ({ default: m.AuthorsScreen })));
const SeriesScreen = lazy(() => import("@/series/SeriesScreen").then((m) => ({ default: m.SeriesScreen })));
const DuplicatesScreen = lazy(() => import("@/duplicate/DuplicatesScreen").then((m) => ({ default: m.DuplicatesScreen })));
const TasksScreen = lazy(() => import("@/task/TasksScreen").then((m) => ({ default: m.TasksScreen })));
const HistoryScreen = lazy(() => import("@/history/HistoryScreen").then((m) => ({ default: m.HistoryScreen })));
const TagsScreen = lazy(() => import("@/tag/TagsScreen").then((m) => ({ default: m.TagsScreen })));
const SettingsDialog = lazy(() => import("@/settings/SettingsDialog").then((m) => ({ default: m.SettingsDialog })));
const CaptureDialog = lazy(() => import("@/capture/CaptureDialog").then((m) => ({ default: m.CaptureDialog })));

/** What stands in a screen's place while its part of the code is read. */
function ScreenReading() {
  return (
    <div className="flex justify-center py-10 text-muted-foreground">
      <Loader2Icon className="size-6 animate-spin" aria-hidden />
    </div>
  );
}

const VIEWS: ItemView[] = ["UNRATED", "RATED", "UPDATED_AFTER_RATING", "ALL"];

/** The hotkeys, every one by its keys' words and what it does. */
const HOTKEYS = ["search", "choose", "open", "grade", "neighbours", "site", "close"] as const;

/**
 * The content types, the one of the works shown named by the address ("/books"); "/" is the type
 * shown last, put in the address. The tags and the universes are every type's: shown over the type
 * shown last. The whole screen below is the type's own.
 */
export function App() {
  const { t } = useTranslation();
  const types = useTypes();
  const screen = useScreen();
  const [remembered, setRemembered] = usePref<string>("type", "");
  const list = types.data ?? [];
  const named = screen.kind === "works" || screen.kind === "models" || screen.kind === "duplicates" || screen.kind === "authors" || screen.kind === "series" ? list.find((t) => t.id === screen.type) : undefined;
  const type = named ?? list.find((t) => t.id === remembered) ?? list[0];
  useEffect(() => {
    if (!type || screen.kind !== "works") return;
    if (screen.type !== type.id) replaceScreen({ kind: "works", type: type.id });
    else if (remembered !== type.id) setRemembered(type.id);
  }, [type, screen, remembered, setRemembered]);
  // The sources' and the catalogue's titles and labels are their plugins' words: read before the screen is drawn
  const worded = usePluginNamespaces(pluginNamespacesOf(list));

  if (types.isLoading || !worded) {
    return (
      <div className="flex min-h-screen items-center justify-center text-muted-foreground">
        <Loader2Icon className="size-8 animate-spin" />
      </div>
    );
  }
  if (!type) {
    return (
      <div className="flex min-h-screen flex-col items-center justify-center gap-2 text-muted-foreground">
        <TelescopeIcon className="size-12 opacity-50" />
        {types.isError ? (
          <div className="text-destructive">{t("App.notResponding", { error: types.error.message })}</div>
        ) : (
          <div>{t("App.noSources")}</div>
        )}
      </div>
    );
  }
  // A new type is a new screen: its filters, its order, its search
  return <TypeScreen key={type.id} type={type} types={list} screen={screen} />;
}

function TypeScreen({ type, types, screen }: { type: ContentTypeInfo; types: ContentTypeInfo[]; screen: Screen }) {
  const { t } = useTranslation();
  const queryClient = useQueryClient();
  const [view, setView] = usePref<ItemView>("view", "UNRATED");
  const [storedSort, setSort] = usePref<SortChoice>(`sort:${type.id}`, BY_SCORE);
  const sort = validSort(storedSort, type, view);
  const [layout, setLayout] = usePref<Layout>("layout", "grid");
  const [storedFacets, setFacets] = usePref<FacetSelection>(`hidden:${type.id}`, NOTHING_HIDDEN);
  const facets = useMemo(() => validSelection(storedFacets), [storedFacets]);
  // The works of a universe asked for (its card's link): the filter of the universes set to it alone — the works of none hidden too —, the rest of the filters kept
  const asked = screen.kind === "works" ? screen.universe : undefined;
  // biome-ignore lint/correctness/useExhaustiveDependencies: once per address asking: the filters it changes are not a reason to set them again
  useEffect(() => {
    if (!asked) return;
    setFacets({ ...facets, [UNIVERSE]: { shown: [asked], withoutHidden: true } });
    replaceScreen({ kind: "works", type: type.id });
  }, [asked]);
  const [hiddenSources, setHiddenSources] = usePref<string[]>(`hiddenSources:${type.id}`, []);
  const [storedRanges, setRanges] = usePref<NumberRanges>(`ranges:${type.id}`, {});
  const ranges = useMemo(() => validRanges(type, storedRanges), [type, storedRanges]);
  // Every filter of the list taken off at once — the sites, the facets' values, the numbers' ranges; the view, the search
  // and the order are not filters and stay
  const [resets, setResets] = useState(0);
  const filtered = hiddenSources.length > 0 || isFiltered(facets) || Object.keys(ranges).length > 0;
  const resetFilters = () => {
    setHiddenSources([]);
    setFacets(NOTHING_HIDDEN);
    setRanges({});
    setResets(resets + 1);
  };
  // The line searched, told by the line of the search once the typing pauses ([SearchLine]): what is typed is the
  // line's own, a letter not drawing the whole screen anew
  const [search, setSearch] = useState("");
  // What the list tells of itself: its number, and whether a new list is being asked for — by the search or another change
  const [listed, setListed] = useState<ListState>({ pending: false, searching: false });
  const total = listed.total;
  const [settingsOpen, setSettingsOpen] = useState(false);
  const jobs = useJobs();
  // The dictionary of universes, of the type that has one
  const universes = types.find((tp) => tp.universes);
  const [captureOpen, setCaptureOpen] = useState(false);
  const settingsSeen = useOpenedOnce(settingsOpen);
  const captureSeen = useOpenedOnce(captureOpen);
  // One function while the screen lives: the board is drawn anew only when what it is given changes
  const openCapture = useCallback(() => setCaptureOpen(true), []);
  // The application stopped from the menu: asked first, unless the user said not to ask again
  const [stopOpen, setStopOpen] = useState(false);
  const [stopped, setStopped] = useState(false);
  const onStop = () => {
    if (!stopsWithoutAsking()) return setStopOpen(true);
    stopApplication().then(() => setStopped(true), () => setStopOpen(true));
  };
  const [theme, setTheme] = useTheme();
  // The window of a source's loads: opened from the menu, kept by their progress in the header
  const [jobDialog, setJobDialog] = useState<string | null>(null);
  const menu = { types, type, screen, theme, onTheme: setTheme, onCapture: () => setCaptureOpen(true), onJobDialog: setJobDialog, onStop };

  // The list asks for the shown sources by name, and for none when all are shown
  const sources = useMemo(() => {
    const hidden = type.sources.filter((s) => hiddenSources.includes(s.id));
    return hidden.length === 0 ? [] : type.sources.filter((s) => !hiddenSources.includes(s.id)).map((s) => s.id);
  }, [type, hiddenSources]);

  // After a retraining the list is NOT re-sorted under the cursor; a button offers it instead
  const model = useModel(type.id);
  const shownTrainedAt = useRef<string | undefined>(undefined);
  const [fresh, setFresh] = useState(false);
  useEffect(() => {
    if (!model.data) return;
    const trainedAt = model.data.trainedAt ?? "";
    if (shownTrainedAt.current === undefined) shownTrainedAt.current = trainedAt;
    else if (trainedAt !== shownTrainedAt.current && !model.data.training) setFresh(true);
  }, [model.data]);
  const refreshList = () => {
    shownTrainedAt.current = model.data?.trainedAt ?? "";
    setFresh(false);
    return queryClient.invalidateQueries({ queryKey: [ITEMS, type.id] });
  };

  const onListState = useCallback((state: ListState) => setListed(state), []);

  const notLoggedIn = jobs.data?.some((j) => j.loggedIn === false);
  if (stopped) return <Stopped />;

  return (
    <div className="min-h-screen">
      <header className="sticky top-0 z-40 border-b bg-background/85 backdrop-blur supports-backdrop-filter:bg-background/70">
        <div className="mx-auto flex h-14 max-w-[1800px] items-center gap-1 px-4 sm:gap-3">
          <div className="flex items-center gap-2 font-semibold">
            <TelescopeIcon className="hidden size-5 sm:block" />
            <span className="hidden 2xl:inline">recommend4me</span>
          </div>
          <ErrorBoundary compact resetKey={type.id} title={t("App.failed.menu")}>
            <ScreenBar {...menu} />
          </ErrorBoundary>
          {/* On a phone the progress takes most of what the icons leave, the menu folded beside it; on a wide screen as much as it says, the menu the rest */}
          <div className="mx-1 min-w-0 flex-[3] sm:flex-none">
            <ErrorBoundary compact resetKey={type.id} title={t("App.failed.jobs")}>
              <JobControl type={type} dialog={jobDialog} onDialog={setJobDialog} onNeedSettings={() => setSettingsOpen(true)} />
            </ErrorBoundary>
          </div>
          <ErrorBoundary compact title={t("App.failed.progress")}>
            <WorkProgress />
            <CardLost />
          </ErrorBoundary>
          <Button
            variant="ghost"
            size="icon"
            onClick={() => setSettingsOpen(true)}
            aria-label={t("App.settings")}
            title={t("App.settings")}
            className="relative"
          >
            <SettingsIcon />
            {notLoggedIn && <span className="absolute top-1.5 right-1.5 size-2 rounded-full bg-maybe" />}
          </Button>
        </div>
      </header>

      <Suspense fallback={<ScreenReading />}>
      {screen.kind === "universes" && universes && (
        <ErrorBoundary title={t("App.failed.universes")}>
          <UniversesScreen type={universes} selected={screen.universe} />
        </ErrorBoundary>
      )}
      {screen.kind === "pairings" && universes && (
        <ErrorBoundary title={t("App.failed.pairings")}>
          <PairingsScreen type={universes} selected={screen.pairing} />
        </ErrorBoundary>
      )}
      {screen.kind === "models" && (
        <ErrorBoundary resetKey={type.id} title={t("App.failed.models")}>
          <ModelsScreen type={type} />
        </ErrorBoundary>
      )}
      {screen.kind === "authors" && (
        <ErrorBoundary resetKey={type.id} title={t("App.failed.authors")}>
          <AuthorsScreen type={type} />
        </ErrorBoundary>
      )}
      {screen.kind === "series" && (
        <ErrorBoundary resetKey={type.id} title={t("App.failed.series")}>
          <SeriesScreen type={type} />
        </ErrorBoundary>
      )}
      {screen.kind === "duplicates" && (
        <ErrorBoundary resetKey={type.id} title={t("App.failed.duplicates")}>
          <DuplicatesScreen type={type} />
        </ErrorBoundary>
      )}
      {screen.kind === "tasks" && (
        <ErrorBoundary title={t("App.failed.tasks")}>
          <TasksScreen />
        </ErrorBoundary>
      )}
      {screen.kind === "history" && (
        <ErrorBoundary title={t("App.failed.history")}>
          <HistoryScreen />
        </ErrorBoundary>
      )}
      {screen.kind === "tags" && (
        <ErrorBoundary title={t("App.failed.tags")}>
          <TagsScreen selected={screen.tag} />
        </ErrorBoundary>
      )}
      </Suspense>
      {screen.kind === "works" && (
      <div className="mx-auto max-w-[1800px] px-4">
        <div className="flex flex-wrap items-center gap-2 py-4">
          {/* Told to a screen reader: the list asked for, then how many works it holds */}
          <span role="status" className="sr-only">
            {listed.pending ? t("App.listPending") : total !== undefined ? t("App.listTotal", { count: total }) : ""}
          </span>
          <AsyncButton
            variant="outline"
            size="icon"
            icon={<RefreshCcwIcon />}
            aria-label={t("App.refreshList")}
            title={t("App.refreshList")}
            onClick={refreshList}
          />
          <Tabs value={view} onValueChange={(v) => setView(v as ItemView)} className="max-[32rem]:min-w-0 max-[32rem]:flex-1">
            <TabsList className="max-[32rem]:grid max-[32rem]:w-full max-[32rem]:grid-cols-2 max-[32rem]:group-data-horizontal/tabs:h-auto">
              {VIEWS.map((v) => (
                <TabsTrigger key={v} value={v} className="px-1.5 max-[32rem]:h-10 max-[32rem]:flex-wrap max-[32rem]:gap-y-0 sm:px-3">
                  {t(`App.view.${v}`)}
                  {/* The number of the list shown is the old list's while a new one is asked for: a wait in its place */}
                  {view === v &&
                    (listed.pending ? (
                      <Loader2Icon className="ml-1 size-3 animate-spin text-muted-foreground" aria-hidden />
                    ) : (
                      total !== undefined && <span className="ml-1 text-xs tabular-nums text-muted-foreground">{total}</span>
                    ))}
                </TabsTrigger>
              ))}
            </TabsList>
          </Tabs>

          <SearchLine searching={listed.searching} onSearch={setSearch} />
          <SearchQualityDialog type={type.id} />

          <SortMenu type={type} view={view} value={sort} searching={search !== ""} onChange={setSort} />

          {fresh && (
            <Button variant="secondary" size="sm" onClick={refreshList}>
              <RefreshCcwIcon /> {t("App.resort")}
            </Button>
          )}

          {/* The filters flow on with everything else, one by one, not as a block of their own */}
          <ErrorBoundary compact resetKey={type.id} title={t("App.failed.filters")}>
            <SourceFilter type={type} hidden={hiddenSources} onChange={setHiddenSources} />
            <FacetFilters type={type.id} value={facets} onChange={setFacets} />
            {/* Drawn anew by a reset: a field holding what is no number, never sent, is emptied too */}
            <NumberFilters key={resets} type={type} value={storedRanges} onChange={setRanges} />
            <Button variant="ghost" size="sm" disabled={!filtered} onClick={resetFilters} title={t("App.resetFiltersHint")}>
              <FilterXIcon /> {t("App.resetFilters")}
            </Button>
          </ErrorBoundary>

          <div className="ml-auto flex items-center gap-1">
            <Tooltip>
              {/* No keyboard on a touch screen, no hotkeys to show */}
              <TooltipTrigger
                render={<Button variant="ghost" size="icon" aria-label={t("App.hotkeys")} className="hidden pointer-fine:inline-flex" />}
              >
                <KeyboardIcon />
              </TooltipTrigger>
              <TooltipContent side="bottom" className="block">
                <table>
                  <tbody>
                    {HOTKEYS.map((h) => (
                      <tr key={h}>
                        <td className="pr-3 font-mono">{t(`App.hotkey.${h}.keys`)}</td>
                        <td>{t(`App.hotkey.${h}`)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </TooltipContent>
            </Tooltip>
            <Tabs value={layout} onValueChange={(v) => setLayout(v as Layout)}>
              <TabsList>
                <TabsTrigger value="grid" aria-label={t("App.layout.grid")} title={t("App.layout.grid")}>
                  <LayoutGridIcon />
                </TabsTrigger>
                <TabsTrigger value="list" aria-label={t("App.layout.list")} title={t("App.layout.list")}>
                  <ListIcon />
                </TabsTrigger>
              </TabsList>
            </Tabs>
          </div>
        </div>

        <main className="pb-10">
          {/* Drawn anew when what it lists changes: another type, view, sorting, search or filter */}
          <ErrorBoundary resetKey={JSON.stringify([type.id, view, sort, search, facets, sources, ranges, layout])} title={t("App.failed.list")}>
            <ItemBoard type={type} view={view} sort={sort} search={search} facets={facets} sources={sources} ranges={ranges} layout={layout} onState={onListState} onExtension={openCapture} />
          </ErrorBoundary>
        </main>
      </div>
      )}

      {/* Read at their first opening, kept after: their closing is drawn as any dialog's */}
      <Suspense>
        {settingsSeen && <SettingsDialog open={settingsOpen} onOpenChange={setSettingsOpen} />}
        {captureSeen && <CaptureDialog open={captureOpen} onOpenChange={setCaptureOpen} />}
      </Suspense>
      <StopDialog open={stopOpen} onOpenChange={setStopOpen} onStopped={() => setStopped(true)} />
      <HashItemDialog />
      <HashSeriesDialog />
    </div>
  );
}
