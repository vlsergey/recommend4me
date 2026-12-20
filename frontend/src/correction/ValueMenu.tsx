import { useContext, useState, type ReactNode } from "react";
import { EllipsisIcon, ExternalLinkIcon, FileSearchIcon, ListChecksIcon, MergeIcon, MoveRightIcon, SplitIcon, Trash2Icon } from "lucide-react";
import { useTranslation } from "react-i18next";
import type { FacetValueInfo } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from "@/components/ui/dropdown-menu";
import { followLink, navigate, screenHref, type Screen } from "@/screen/screens";
import { MergeCharacter, splitCharacter } from "@/universe/MergeCharacter";
import { MARKED_FACETS, MarksMenu, MarksSheet } from "./CharacterMarks";
import type { Corrections } from "./useCorrections";
import { ValueActions, type AskedValue } from "./valueActions";

/** The two facets of characters: a character is in one of them only, and moves between them. */
const OTHER_CHARACTERS: Record<string, string> = { characters: "secondary-characters", "secondary-characters": "characters" };

const PAIRINGS = "pairings";

type Choice = { label: string; icon: ReactNode } & ({ screen: Screen } | { press: () => Promise<unknown> });

/**
 * What can be done with a value, the evidence aside: by a chip's menu and by a finger's sheet alike. Of a character
 * ([shown]), made one with another — the dialog of it ([merging]) shown beside the menu — or parted from each one
 * merged into it.
 */
function useChoices(asked: AskedValue, corrections: Corrections, tag: boolean, shown?: FacetValueInfo): { choices: Choice[]; merging: ReactNode } {
  const { t } = useTranslation("correction");
  const [merge, setMerge] = useState(false);
  const { facet, value } = asked;
  const other = OTHER_CHARACTERS[facet];
  const character = other && shown ? Number(value) : undefined;
  const choices: Choice[] = [];
  if (tag) choices.push({ label: t("ValueMenu.page"), icon: <ExternalLinkIcon />, screen: { kind: "tags", tag: value } });
  if (facet === PAIRINGS) choices.push({ label: t("ValueMenu.toConfirm"), icon: <ListChecksIcon />, screen: { kind: "pairings", pairing: value } });
  if (other)
    choices.push({
      label: t(facet === "characters" ? "ValueMenu.toSecondary" : "ValueMenu.toMain"),
      icon: <MoveRightIcon />,
      press: () => corrections.answerCharacter(other, { character: Number(value) }, true),
    });
  if (tag) choices.push({ label: t("ValueMenu.ignore"), icon: <Trash2Icon />, press: () => corrections.ignoreTag(facet, value) });
  if (character !== undefined) {
    choices.push({ label: t("ValueMenu.merge"), icon: <MergeIcon />, press: async () => setMerge(true) });
    for (const m of shown?.merged ?? [])
      choices.push({
        label: t("ValueMenu.split", { name: m.name }),
        icon: <SplitIcon />,
        press: () => corrections.relateCharacters(() => splitCharacter(m.number)),
      });
  }
  const merging = character !== undefined && merge && (
    <MergeCharacter
      source={corrections.source}
      character={{ number: character, name: asked.name }}
      open={merge}
      onOpenChange={setMerge}
      relate={corrections.relateCharacters}
    />
  );
  return { choices, merging };
}

/**
 * ⋯ on a chip, shown when it is pointed at: a finger has the sheet of the name instead. Of a character ([shown]), its
 * marks besides (docs/tagging.md, section 2a).
 */
export function ValueMenu({ asked, corrections, tag, shown }: { asked: AskedValue; corrections: Corrections; tag: boolean; shown?: FacetValueInfo }) {
  const { t } = useTranslation("correction");
  const actions = useContext(ValueActions);
  const { choices, merging } = useChoices(asked, corrections, tag, shown);
  return (
    <>
      <DropdownMenu>
        <DropdownMenuTrigger
          render={
            <Button
              variant="ghost"
              size="icon-xs"
              className="size-4 rounded-sm text-muted-foreground opacity-0 group-hover:opacity-100 focus-visible:opacity-100 aria-expanded:opacity-100 pointer-coarse:hidden"
              title={t("ValueMenu.title")}
              aria-label={t("ValueMenu.title")}
            />
          }
        >
          <EllipsisIcon className="size-3" />
        </DropdownMenuTrigger>
        <DropdownMenuContent className="w-auto">
          {actions && (
            <DropdownMenuItem onClick={() => actions.evidence(asked)}>
              <FileSearchIcon /> {t("ValueMenu.evidence")}
            </DropdownMenuItem>
          )}
          {choices.map((c) => (
            <DropdownMenuItem key={c.label} onClick={() => ("screen" in c ? navigate(c.screen) : void c.press().catch(() => undefined))}>
              {c.icon} {c.label}
            </DropdownMenuItem>
          ))}
          {shown?.ref.kind === "character" && MARKED_FACETS.has(asked.facet) && <MarksMenu facet={asked.facet} character={shown.ref.character} value={shown} corrections={corrections} />}
        </DropdownMenuContent>
      </DropdownMenu>
      {merging}
    </>
  );
}

/**
 * A chip's name to a finger: a press opens a sheet from the bottom of the screen with the evidence
 * and what a pointer finds in ⋯. To a pointer it is the [children] as they are.
 */
export function ValueName({
  asked,
  corrections,
  tag,
  shown,
  children,
}: {
  asked: AskedValue;
  corrections: Corrections;
  tag: boolean;
  /** The value as the chip shows it: of a character, its marks set from the sheet. */
  shown?: FacetValueInfo;
  children: ReactNode;
}) {
  const [open, setOpen] = useState(false);
  const actions = useContext(ValueActions);
  const { choices, merging } = useChoices(asked, corrections, tag, shown);
  return (
    <>
      {merging}
      <span className="pointer-coarse:hidden">{children}</span>
      <button type="button" className="hidden min-h-11 items-center text-left pointer-coarse:inline-flex" onClick={() => setOpen(true)}>
        {shown?.marks?.length ? children : asked.name}
      </button>
      <Dialog open={open} onOpenChange={setOpen}>
        <DialogContent className="top-auto bottom-0 left-0 flex max-h-[85dvh] w-screen max-w-none translate-x-0 translate-y-0 flex-col overflow-y-auto rounded-none rounded-t-xl sm:w-screen">
          <DialogHeader>
            <DialogTitle>{asked.name}</DialogTitle>
            {(asked.summary || asked.sites) && <DialogDescription>{[asked.sites, asked.summary].filter(Boolean).join(". ")}</DialogDescription>}
          </DialogHeader>
          <div className="flex flex-wrap gap-1">
            {choices.map((c) =>
              "screen" in c ? (
                <Button key={c.label} variant="outline" nativeButton={false} render={<a href={screenHref(c.screen)} onClick={(e) => followLink(e, c.screen)} />}>
                  {c.icon} {c.label}
                </Button>
              ) : (
                <AsyncButton key={c.label} variant="outline" icon={c.icon} onClick={c.press}>
                  {c.label}
                </AsyncButton>
              ),
            )}
          </div>
          {open && shown?.ref.kind === "character" && MARKED_FACETS.has(asked.facet) && <MarksSheet facet={asked.facet} character={shown.ref.character} value={shown} corrections={corrections} />}
          {open && actions?.evidenceBody(asked)}
        </DialogContent>
      </Dialog>
    </>
  );
}
