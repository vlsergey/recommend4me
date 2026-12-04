import { useState } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { ArrowDownToLineIcon, ArrowLeftIcon, ChevronRightIcon, ExternalLinkIcon, LibraryIcon, Loader2Icon, PencilIcon, RefreshCwIcon, Trash2Icon, Undo2Icon, UnlinkIcon, UsersIcon, XIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, ensureOk, unwrap, type ContentTypeInfo, type UniverseEntryInfo, type UniverseEntryRemoval, type UniverseInfo } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { ago, formatDate } from "@/i18n/format";
import { sourceTitle } from "@/i18n/label";
import { cn } from "@/lib/utils";
import { followLink, screenHref } from "@/screen/screens";
import { CatalogueSearch } from "./CatalogueSearch";
import { EntryCharacters } from "./EntryCharacters";
import { EntryRemoval } from "./EntryRemoval";
import { LocalNameEdit } from "./LocalName";
import { SimilarUniverses } from "./SimilarUniverses";
import { SiteFandomName } from "./SiteFandomName";
import { entryRef, UNIVERSES, useDictionaryChanged, useUniverses } from "./universeQueries";

/** The query of one universe as it is now. */
export function universeQuery(typeId: string, value: string) {
  return {
    queryKey: [UNIVERSES, typeId, "one", value],
    queryFn: async () => unwrap(await api.GET("/api/universes/one", { params: { query: { universe: value } } })),
  };
}

/**
 * A UNIVERSE OPENED: its name — the user's, its entry's, its sites' fandom's of the most works —
 * whether the characters of its entries are read, the sites' fandoms bound to it (one taken out to a
 * universe of its own), the entries of the catalogue it is bound to (with their characters when
 * read) and the search to bind one more, the universes above and under it, and the universes alike
 * it, to merge, put under or above, or tell apart.
 */
export function UniverseCard({ type, value }: { type: ContentTypeInfo; value: string }) {
  const { t } = useTranslation("universe");
  const info = useQuery(universeQuery(type.id, value));
  const u = info.data;
  return (
    <section className="flex min-w-0 flex-col gap-4 text-sm">
      <a
        href={screenHref({ kind: "universes" })}
        onClick={(e) => followLink(e, { kind: "universes" })}
        className="inline-flex items-center gap-1 text-muted-foreground hover:text-foreground lg:hidden"
      >
        <ArrowLeftIcon className="size-4" /> {t("UniverseCard.allUniverses")}
      </a>
      {info.isLoading && <Loader2Icon className="size-5 animate-spin text-muted-foreground" />}
      {info.isError && <p className="text-destructive">{t("UniverseCard.loadFailed", { error: info.error.message })}</p>}
      {u && (
        <>
          <Header type={type} universe={u} />
          <Sites type={type} universe={u} />
          <Entries type={type} universe={u} />
          <Around type={type} universe={u} />
          <SimilarUniverses type={type} universe={u} />
        </>
      )}
    </section>
  );
}

/** What to ask again after the universe [value] changed: it, the universes, the works. */
function useChanged(typeId: string, value: string) {
  const queryClient = useQueryClient();
  const changed = useDictionaryChanged(typeId);
  return async () => {
    await queryClient.invalidateQueries({ queryKey: [UNIVERSES, typeId, "one", value] });
    await changed(true);
  };
}

/** The name and its giving, the description, the characters read or not and the reading again. */
function Header({ type, universe: u }: { type: ContentTypeInfo; universe: UniverseInfo }) {
  const { t } = useTranslation("universe");
  const changed = useChanged(type.id, u.value);
  const [editing, setEditing] = useState(false);
  const [name, setName] = useState(u.ownName ?? "");
  const rename = async (given?: string) => {
    ensureOk(await api.PUT("/api/universes/name", { body: { universe: u.value, name: given } }));
    await changed();
    setEditing(false);
  };
  const read = async (on: boolean) => {
    ensureOk(await api.PUT("/api/universes/characters", { body: { universe: u.value, read: on } }));
    await changed();
  };
  const refresh = async () => {
    ensureOk(await api.POST("/api/universes/refresh", { body: { universe: u.value } }));
    await changed();
  };
  return (
    <header className="flex flex-col gap-2">
      <h1 className="flex flex-wrap items-center gap-2 text-xl font-semibold">
        {editing ? (
          <form
            className="flex flex-wrap items-center gap-1"
            onSubmit={(e) => {
              e.preventDefault();
              void rename(name.trim() || undefined);
            }}
          >
            <Input value={name} onChange={(e) => setName(e.target.value)} placeholder={u.calculatedName ?? u.name} className="w-72" autoFocus />
            <AsyncButton size="sm" onClick={() => rename(name.trim() || undefined)}>
              {t("UniverseCard.save")}
            </AsyncButton>
            <Button size="sm" variant="ghost" onClick={() => setEditing(false)}>
              {t("UniverseCard.cancel")}
            </Button>
          </form>
        ) : (
          <>
            {u.name}
            <Button
              variant="ghost"
              size="icon-xs"
              onClick={() => {
                setName(u.ownName ?? "");
                setEditing(true);
              }}
              title={t("UniverseCard.rename")}
              aria-label={t("UniverseCard.rename")}
            >
              <PencilIcon />
            </Button>
            {u.ownName && (
              <AsyncButton variant="ghost" size="icon-xs" onClick={() => rename(undefined)} title={t("UniverseCard.ownNameBack")} aria-label={t("UniverseCard.ownNameBack")} icon={<Undo2Icon />} />
            )}
          </>
        )}
      </h1>
      {u.ownName && u.calculatedName && <p className="text-xs text-muted-foreground">{t("UniverseCard.sitesName", { name: u.calculatedName })}</p>}
      {u.description && <p className="text-muted-foreground">{u.description}</p>}
      <div className="flex flex-wrap items-center gap-2">
        {/* Its works in the list of the works: the filter of the universes set to it alone */}
        <a
          href={screenHref({ kind: "works", type: type.id, universe: u.value })}
          onClick={(e) => followLink(e, { kind: "works", type: type.id, universe: u.value })}
          className="inline-flex items-center gap-1 text-muted-foreground underline-offset-2 hover:text-foreground hover:underline"
          title={t("UniverseCard.worksHint")}
        >
          <LibraryIcon className="size-3.5" />
          {u.works == null ? t("UniverseCard.worksUncounted") : t("UniverseCard.works", { count: u.works })}
        </a>
        <AsyncButton
          size="sm"
          variant={u.characters ? "secondary" : "outline"}
          aria-pressed={u.characters}
          onClick={() => read(!u.characters)}
          disabled={u.entries.length === 0 && !u.characters}
          title={t(u.entries.length === 0 ? "UniverseCard.charactersNoEntry" : u.characters ? "UniverseCard.charactersOnHint" : "UniverseCard.charactersOffHint")}
          icon={<UsersIcon />}
        >
          {u.characters ? t("UniverseCard.charactersOn", { count: u.characterCount }) : t("UniverseCard.charactersOff")}
        </AsyncButton>
        {u.entries.length > 0 && (
          <AsyncButton size="sm" variant="ghost" onClick={refresh} title={t("UniverseCard.refreshHint")} icon={<RefreshCwIcon />}>
            {t("UniverseCard.refresh")}
          </AsyncButton>
        )}
      </div>
    </header>
  );
}

/**
 * The sites' fandoms bound to the universe, of the most works first; of several, one taken out to a universe of its
 * own — or put down: taken out to a universe of its own under this one, a part of it (a film of a franchise); one no
 * work has let go of, the universe staying of the others (a name a site's dump left beside the one its pages give).
 */
function Sites({ type, universe: u }: { type: ContentTypeInfo; universe: UniverseInfo }) {
  const { t } = useTranslation("universe");
  const changed = useChanged(type.id, u.value);
  const takeOut = async (source: string, key: string, under: boolean) => {
    ensureOk(await api.PUT("/api/universes/binding", { body: { source, key, under } }));
    await changed();
  };
  const letGo = async (source: string, key: string) => {
    ensureOk(await api.DELETE("/api/universes/binding", { params: { query: { source, key } } }));
    await changed();
  };
  return (
    <section className="flex flex-col gap-1">
      <h2 className="font-semibold">{t("UniverseCard.sites")}</h2>
      {u.sites.length === 0 && <p className="text-muted-foreground">{t("UniverseCard.noSites")}</p>}
      <ul className="flex flex-col divide-y rounded-lg border">
        {u.sites.map((s) => (
          <li key={`${s.source}/${s.key}`} className="flex flex-wrap items-center gap-2 px-3 py-1.5">
            <span className="text-xs text-muted-foreground">{sourceTitle(s.source)}</span>
            <SiteFandomName site={s} className="font-medium" />
            <span className="text-xs text-muted-foreground tabular-nums">{s.works == null ? t("UniverseCard.worksUncounted") : t("UniverseCard.works", { count: s.works })}</span>
            {/* What the site says the fandom is of, under its name */}
            {s.description && <span className="order-last basis-full text-xs text-muted-foreground">{s.description}</span>}
            {u.sites.length > 1 && (
              <span className="ml-auto flex gap-1">
                <AsyncButton size="xs" variant="ghost" onClick={() => takeOut(s.source, s.key, true)} title={t("UniverseCard.putDownHint")} icon={<ArrowDownToLineIcon />}>
                  {t("UniverseCard.putDown")}
                </AsyncButton>
                <AsyncButton size="xs" variant="ghost" onClick={() => takeOut(s.source, s.key, false)} title={t("UniverseCard.takeOutHint")} icon={<UnlinkIcon />}>
                  {t("UniverseCard.takeOut")}
                </AsyncButton>
                {s.works === 0 && (
                  <AsyncButton size="xs" variant="ghost" onClick={() => letGo(s.source, s.key)} title={t("UniverseCard.letGoHint")} icon={<Trash2Icon />}>
                    {t("UniverseCard.letGo")}
                  </AsyncButton>
                )}
              </span>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}

/** The entries of the catalogue the universe is bound to, each unbound by its button, and the search to bind one more. */
function Entries({ type, universe: u }: { type: ContentTypeInfo; universe: UniverseInfo }) {
  const { t } = useTranslation("universe");
  return (
    <section className="flex flex-col gap-2">
      <h2 className="font-semibold">{t("UniverseCard.entries")}</h2>
      {u.entries.length === 0 && <p className="text-muted-foreground">{t("UniverseCard.noEntries")}</p>}
      {u.entries.length > 0 && (
        <ul className="flex flex-col divide-y rounded-lg border">
          {u.entries.map((e) => (
            <EntryRow key={e.value} type={type} universe={u} entry={e} />
          ))}
        </ul>
      )}
      <CatalogueSearch type={type} forUniverse={u} typed={u.entries.length === 0 ? u.name : ""} />
    </section>
  );
}

function EntryRow({ type, universe: u, entry: e }: { type: ContentTypeInfo; universe: UniverseInfo; entry: UniverseEntryInfo }) {
  const { t } = useTranslation("universe");
  const changed = useChanged(type.id, u.value);
  const [open, setOpen] = useState(false);
  // What unbinding the entry's last universe takes, asked to be confirmed (#38)
  const [removal, setRemoval] = useState<UniverseEntryRemoval | null>(null);
  const unbind = async (confirmed: boolean) => {
    ensureOk(await api.PUT("/api/universes/entry", { body: { universe: u.value, catalogue: e.catalogue, entry: e.entry, bound: false, confirmed } }));
    setRemoval(null);
    await changed();
  };
  const unbindAsked = async () => {
    const told = unwrap(await api.GET("/api/universes/entry/removal", { params: { query: { universe: u.value, catalogue: e.catalogue, entry: e.entry } } }));
    if (told.removed) setRemoval(told);
    else await unbind(false);
  };
  return (
    <li className={cn("flex flex-col gap-2 px-3 py-2", open && "bg-muted/30")}>
      <div className="flex flex-wrap items-start gap-2">
        {u.characters && (
          <Button variant="ghost" size="icon-sm" onClick={() => setOpen(!open)} aria-expanded={open} title={t(open ? "UniverseCard.hideCharacters" : "UniverseCard.showCharacters")}>
            <ChevronRightIcon className={cn("transition-transform", open && "rotate-90")} />
          </Button>
        )}
        <div className="min-w-0 flex-1 basis-60">
          <span className="font-medium">{e.name}</span>
          {e.localName && <span className="ml-1.5 text-xs text-muted-foreground">{t("UniverseCard.catalogueName", { name: e.catalogueName })}</span>}
          <span className="ml-2 font-mono text-xs text-muted-foreground">{e.entry}</span>
          <a href={e.url} target="_blank" rel="noreferrer" className="ml-1.5 inline-flex align-middle text-muted-foreground hover:text-foreground" title={t("UniverseCard.wikidataPage")}>
            <ExternalLinkIcon className="size-3.5" />
          </a>
          <LocalNameEdit catalogue={e.catalogue} entry={e.entry} localName={e.localName} catalogueName={e.catalogueName} onSaved={changed} />
          {e.description && <div className="text-muted-foreground">{e.description}</div>}
          <div className="flex flex-wrap gap-x-2 text-xs text-muted-foreground">
            {u.characters && (
              <span>
                {e.total !== e.characters
                  ? t("UniverseCard.charactersOfTotal", { count: e.characters, total: e.total })
                  : t("UniverseCard.characters", { count: e.characters })}
              </span>
            )}
            <span title={formatDate(e.refreshedAt)}>{t("UniverseCard.refreshed", { ago: ago(e.refreshedAt) })}</span>
            {e.failedAt && <span className="text-destructive">{t("UniverseCard.askFailed", { ago: ago(e.failedAt) })}</span>}
          </div>
        </div>
        <AsyncButton size="sm" variant="ghost" onClick={unbindAsked} title={t("UniverseCard.unbindHint")} icon={<XIcon />}>
          {t("UniverseCard.unbind")}
        </AsyncButton>
        <EntryRemoval name={e.name} removal={removal} onCancel={() => setRemoval(null)} onRemove={() => unbind(true)} />
      </div>
      {open && <EntryCharacters type={type} entry={entryRef(e)} />}
    </li>
  );
}

/** The universes above and under this one, each a link, the link taken back by ✕. */
function Around({ type, universe: u }: { type: ContentTypeInfo; universe: UniverseInfo }) {
  const { t } = useTranslation("universe");
  const changed = useChanged(type.id, u.value);
  // The names of the universes above and under it alone, by their values
  const around = useUniverses(type.id, { values: [...u.parents, ...u.children] }, u.parents.length + u.children.length > 0);
  const nameOf = (v: string) => around.data?.universes.find((d) => d.value === v)?.name ?? v;
  const untie = async (other: string) => {
    ensureOk(await api.PUT("/api/universes/relation", { body: { universe: u.value, other, relation: "NONE" } }));
    await changed();
  };
  const row = (label: string, values: string[]) =>
    values.length > 0 && (
      <div className="flex flex-wrap items-center gap-1">
        <span className="text-muted-foreground">{label}</span>
        {values.map((v) => (
          <span key={v} className="inline-flex items-center gap-0.5 rounded border px-1.5">
            <a href={screenHref({ kind: "universes", universe: v })} onClick={(e) => followLink(e, { kind: "universes", universe: v })} className="hover:underline">
              {nameOf(v)}
            </a>
            <AsyncButton size="icon-xs" variant="ghost" onClick={() => untie(v)} title={t("UniverseCard.untie")} aria-label={t("UniverseCard.untie")} icon={<XIcon />} />
          </span>
        ))}
      </div>
    );
  if (u.parents.length === 0 && u.children.length === 0) return null;
  return (
    <section className="flex flex-col gap-1">
      {row(t("UniverseCard.parents"), u.parents)}
      {row(t("UniverseCard.children"), u.children)}
    </section>
  );
}
