import { useEffect, useState } from "react";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { Loader2Icon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, ensureOk, unwrap, type CharacterRef } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { cn } from "@/lib/utils";

/** How many characters a search offers at most. */
const OFFERED = 20;

/** The character [character] (its number) parted from the one it is merged into: a character of its own again. */
export async function splitCharacter(character: number) {
  ensureOk(await api.DELETE("/api/characters/relation", { params: { query: { character } } }));
}

/**
 * "ONE CHARACTER WITH…" (owner, 2026-12-10): the [character] merged into another found by its name among the
 * characters of the dictionary ([source]'s field of characters), both kept — what the merge will do shown before it is
 * confirmed: the one it goes into (of one merged into another, that other), those merged into it going with it, how
 * many works' answers are read as the main one's. Confirmed, [relate] is given the merge to send and to show the
 * screen as it is kept after it (docs/ui.md, section 4); the dialog closes once it is.
 */
export function MergeCharacter({
  source,
  character,
  open,
  onOpenChange,
  relate,
}: {
  source: string;
  character: CharacterRef;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  relate: (merge: () => Promise<unknown>) => Promise<unknown>;
}) {
  const { t } = useTranslation("universe");
  const [name, setName] = useState("");
  const [query, setQuery] = useState("");
  const [picked, setPicked] = useState<number>();
  useEffect(() => {
    const timer = setTimeout(() => setQuery(name.trim()), 250);
    return () => clearTimeout(timer);
  }, [name]);
  const found = useQuery({
    queryKey: ["facet-values", source, "characters", query],
    enabled: open && query !== "",
    queryFn: async () =>
      unwrap(await api.GET("/api/sources/{source}/facets/{facet}/values", { params: { path: { source, facet: "characters" }, query: { query, limit: OFFERED } } })),
    placeholderData: keepPreviousData,
  });
  const preview = useQuery({
    queryKey: ["character-merge", character.number, picked],
    enabled: open && picked !== undefined,
    queryFn: async () =>
      unwrap(await api.GET("/api/characters/relation", { params: { query: { character: character.number, main: picked ?? 0 } } })),
    // Asked of what is now, never shown of a merge done before
    gcTime: 0,
  });
  // The characters found but this one, each by its number
  const offered = (found.data ?? []).flatMap((v) => (v.ref.kind === "character" && v.ref.character !== character.number ? [{ key: v.key, name: v.name, character: v.ref.character }] : []));
  const p = preview.data;
  const merge = () =>
    relate(async () => {
      unwrap(await api.PUT("/api/characters/relation", { body: { character: character.number, main: picked ?? 0 } }));
      onOpenChange(false);
    });
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="flex max-h-[85dvh] flex-col">
        <DialogHeader>
          <DialogTitle>{t("MergeCharacter.title", { name: character.name })}</DialogTitle>
          <DialogDescription>{t("MergeCharacter.hint")}</DialogDescription>
        </DialogHeader>
        <Input value={name} onChange={(e) => setName(e.target.value)} placeholder={t("MergeCharacter.search")} type="search" autoFocus />
        <ul className="flex min-h-0 flex-col overflow-y-auto">
          {found.isFetching && offered.length === 0 && <Loader2Icon className="mx-auto my-2 size-4 animate-spin text-muted-foreground" />}
          {found.isError && <li className="text-xs text-destructive">{found.error.message}</li>}
          {query !== "" && found.isSuccess && !found.isPlaceholderData && offered.length === 0 && (
            <li className="text-xs text-muted-foreground">{t("MergeCharacter.none")}</li>
          )}
          {offered.map((v) => (
            <li key={v.key}>
              <button
                type="button"
                aria-pressed={v.character === picked}
                onClick={() => setPicked(v.character)}
                className={cn("w-full rounded px-2 py-1 text-left hover:bg-muted", v.character === picked && "bg-secondary")}
              >
                {v.name}
              </button>
            </li>
          ))}
        </ul>
        {preview.isError && <p className="text-sm text-destructive">{preview.error.message}</p>}
        {preview.isFetching && <Loader2Icon className="size-4 animate-spin text-muted-foreground" />}
        {p && !preview.isFetching && (
          <div className="flex flex-col gap-1 rounded-lg border p-2 text-sm">
            <p>{t("MergeCharacter.into", { name: p.character.name, main: p.main.name })}</p>
            {p.main.description && <p className="text-xs text-muted-foreground">{p.main.description}</p>}
            {p.asked && <p className="text-muted-foreground">{t("MergeCharacter.askedMerged", { asked: p.asked.name, main: p.main.name })}</p>}
            {p.carried.length > 0 && (
              <p className="text-muted-foreground">{t("MergeCharacter.carried", { names: p.carried.map((c) => c.name).join(", "), main: p.main.name })}</p>
            )}
            <p className="text-muted-foreground">{t("MergeCharacter.works", { count: p.works, main: p.main.name })}</p>
          </div>
        )}
        <DialogFooter>
          <Button variant="outline" onClick={() => onOpenChange(false)}>
            {t("MergeCharacter.cancel")}
          </Button>
          <AsyncButton disabled={!p || preview.isFetching} onClick={merge}>
            {t("MergeCharacter.merge")}
          </AsyncButton>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
