import { useState } from "react";
import { keepPreviousData, type UseQueryResult, useQueryClient } from "@tanstack/react-query";
import { Loader2Icon, UsersIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, unwrap, type AuthorKind, type AuthorPage, type ContentTypeInfo } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Refreshable } from "@/components/Refreshable";
import { Input } from "@/components/ui/input";
import { Tabs, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { sourceShort, sourceTitle } from "@/i18n/label";
import { useCalmUpdates } from "@/lib/useCalmUpdates";
import { usePref } from "@/lib/usePref";
import { useSettled } from "@/lib/useSettled";
import { cn } from "@/lib/utils";
import { AuthorCard } from "./AuthorCard";
import { type Has, Offers } from "./AuthorOffers";
import { Accounts, authorName, authorsKey, EntryLinks } from "./pieces";

/** How many authors a page shows, and how many more each "more" adds. */
const PAGE = 50;


/** Which list the screen shows: the pairs offered, every author, the pairs said to be partly one, those told apart. */
type Shown = "offers" | "all" | "partial" | "different";

const KINDS: AuthorKind[] = ["ALL", "MERGED", "CATALOGUED"];

const HAS: Has[] = ["any", "yes", "no"];

/**
 * THE SCREEN OF THE NORMALIZED AUTHORS of a content type: the authors of the sites, each at first a
 * writer of their own, merged by the user on the evidence of their works, never of their names. The
 * pairs offered are answered on where they stand — one author, different, partly one; every author
 * is found by a name on its own tab; a name anywhere opens the author's card, with their accounts, their
 * entry of Wikidata, every pair with them and their works ([AuthorCard]). Nothing read again for an
 * answer on the tabs: as often as chosen.
 */
export function AuthorsScreen({ type }: { type: ContentTypeInfo }) {
  const { t } = useTranslation("author");
  const [shown, setShown] = useState<Shown>("offers");
  const [opened, setOpened] = useState<number | null>(null);
  // Of every site of authors: whether one of the two of a pair has an account there, kept for the type
  const [has, setHas] = usePref<Record<string, Has>>(`authors.has.${type.id}`, {});
  const sites = type.sources.filter((s) => s.facets.some((f) => f.role === "AUTHOR")).map((s) => s.id);
  return (
    <div className="mx-auto flex max-w-6xl flex-col gap-4 px-4 py-4">
      <header className="flex flex-col gap-1">
        <h1 className="flex items-center gap-2 text-xl font-semibold">
          <UsersIcon className="size-5" /> {t("AuthorsScreen.title")}
        </h1>
        <p className="text-sm text-muted-foreground">{t("AuthorsScreen.description")}</p>
      </header>
      <div className="flex flex-wrap items-center gap-2">
        <Tabs value={shown} onValueChange={(v) => setShown(v as Shown)}>
          <TabsList>
            <TabsTrigger value="offers">{t("AuthorsScreen.offers")}</TabsTrigger>
            <TabsTrigger value="all">{t("AuthorsScreen.all")}</TabsTrigger>
            <TabsTrigger value="partial">{t("AuthorsScreen.partial")}</TabsTrigger>
            <TabsTrigger value="different">{t("AuthorsScreen.different")}</TabsTrigger>
          </TabsList>
        </Tabs>
      </div>
      {shown !== "all" && sites.length > 1 && (
        <div className="flex flex-wrap items-center gap-x-4 gap-y-2 text-sm">
          <span className="text-muted-foreground">{t("AuthorsScreen.sites")}</span>
          {sites.map((site) => (
            <div key={site} className="flex items-center gap-1.5">
              <span className="text-muted-foreground" title={t("AuthorsScreen.siteHint", { site: sourceTitle(site) })}>
                {sourceShort(site)}
              </span>
              <Tabs value={has[site] ?? "any"} onValueChange={(v) => setHas({ ...has, [site]: v as Has })}>
                <TabsList>
                  {HAS.map((h) => (
                    <TabsTrigger key={h} value={h}>
                      {t(`AuthorsScreen.has.${h}`)}
                    </TabsTrigger>
                  ))}
                </TabsList>
              </Tabs>
            </div>
          ))}
        </div>
      )}
      {shown === "all" ? (
        <AllAuthors type={type} onOpen={setOpened} />
      ) : (
        <Offers key={shown} type={type} said={shown === "offers" ? "OFFERED" : shown === "partial" ? "PARTIAL" : "DIFFERENT"} has={has} area="authors" onOpen={setOpened} />
      )}
      {opened !== null && <AuthorCard key={opened} type={type} id={opened} onOpen={setOpened} onClose={() => setOpened(null)} />}
    </div>
  );
}

/** Every author with works, the most works first: found by a name, narrowed to the merged or those of an entry. */
function AllAuthors({ type, onOpen }: { type: ContentTypeInfo; onOpen: (id: number) => void }) {
  const { t } = useTranslation("author");
  const [kind, setKind] = useState<AuthorKind>("ALL");
  const [typed, setTyped] = useState("");
  const search = useSettled(typed.trim());
  const [limit, setLimit] = useState(PAGE);
  // Another search: from the first page again
  const [searched, setSearched] = useState(search);
  if (searched !== search) {
    setSearched(search);
    setLimit(PAGE);
  }
  const queryClient = useQueryClient();
  const listOf = (count: number) => ({
    queryKey: [...authorsKey(type.id), "list", kind, search, count],
    queryFn: async () =>
      unwrap(await api.GET("/api/types/{type}/authors", { params: { path: { type: type.id }, query: { kind, search: search || undefined, offset: 0, limit: count } } })),
  });
  // The rows shown stay while more of them are read
  return (
    <Refreshable id="authors" read={{ ...listOf(limit), placeholderData: keepPreviousData }}>
      {(list, controls) => (
        <div className="flex flex-col gap-3">
          <div className="flex flex-wrap items-center gap-2">
            <Input value={typed} onChange={(e) => setTyped(e.target.value)} placeholder={t("All.search")} aria-label={t("All.search")} className="max-w-xs" />
            <Tabs
              value={kind}
              onValueChange={(v) => {
                setKind(v as AuthorKind);
                setLimit(PAGE);
              }}
            >
              <TabsList>
                {KINDS.map((k) => (
                  <TabsTrigger key={k} value={k}>
                    {t(`All.kind.${k}`)}
                  </TabsTrigger>
                ))}
              </TabsList>
            </Tabs>
            {list.data && <span className="text-sm text-muted-foreground tabular-nums">{t("All.total", { count: list.data.total })}</span>}
            <span className="ml-auto">{controls}</span>
          </div>
          <AuthorRows
            list={list}
            onOpen={onOpen}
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

/** The authors as read, shown calmly ([useCalmUpdates]), a page more on asking. */
function AuthorRows({ list, onOpen, more }: { list: UseQueryResult<AuthorPage>; onOpen: (id: number) => void; more: () => Promise<void> }) {
  const { t } = useTranslation("author");
  const data = list.data;
  const calm = useCalmUpdates(data?.authors, (a) => String(a.id), (a, b) => JSON.stringify(a) === JSON.stringify(b));
  const authors = calm.shown ?? [];
  return (
    <>
      {calm.locked && <Loader2Icon className="size-4 animate-spin text-muted-foreground" />}
      {list.isLoading && <p className="text-sm text-muted-foreground">{t("Offers.loading")}</p>}
      {list.isError && <p className="text-sm text-destructive">{t("Offers.failed", { error: list.error.message })}</p>}
      {data && authors.length === 0 && <p className="text-sm text-muted-foreground">{t("All.none")}</p>}
      {authors.length > 0 && (
        <ul className={cn("flex flex-col divide-y rounded-lg border", calm.locked && "pointer-events-none")} aria-busy={calm.locked}>
          {authors.map((a) => (
            <li key={a.id} ref={calm.rowRef(String(a.id))} className="flex flex-wrap items-baseline gap-x-3 gap-y-0.5 px-3 py-1.5">
              <button type="button" disabled={calm.locked} className="min-w-0 truncate text-left font-medium underline-offset-2 hover:underline" title={t("AuthorHead.openHint")} onClick={() => onOpen(a.id)}>
                {authorName(a)}
              </button>
              <EntryLinks author={a} />
              <Accounts author={a} />
              <span className="ml-auto text-xs text-muted-foreground tabular-nums">{t("Card.works", { count: a.works })}</span>
            </li>
          ))}
        </ul>
      )}
      {data && data.total > authors.length && (
        <AsyncButton
          variant="outline"
          size="sm"
          className="self-start"
          disabled={calm.locked}
          onClick={more}
        >
          {t("Offers.more", { count: Math.min(PAGE, data.total - authors.length) })}
        </AsyncButton>
      )}
    </>
  );
}
