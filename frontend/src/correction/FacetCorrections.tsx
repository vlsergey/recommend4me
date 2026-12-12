import { Fragment, useContext, useState, type ReactNode } from "react";
import { useQueries, useQueryClient } from "@tanstack/react-query";
import { CheckIcon, Loader2Icon, SearchIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import type { Candidate, FacetValueInfo, ItemFacet, ItemRef, SourceInfo, SuggestedValue, TagGroupKey } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { ChanceMark, unlikely } from "@/facet/FacetValueMarks";
import { decided, useLaterOffers, useStableOrder } from "@/facet/valueOrder";
import { label, sourceShort, valueName } from "@/i18n/label";
import { cn } from "@/lib/utils";
import { SuggestedChip } from "@/suggestion/Suggestions";
import { candidatesQuery, shownWhileRead, useCandidates } from "@/suggestion/useSuggestions";
import { groupOf, useTagGroups } from "@/tag/tagGroups";
import { TagNameLink } from "@/tag/TagNameLink";
import { TagsByText } from "@/tagtext/TagsByText";
import { AddFacetValue } from "./AddFacetValue";
import { AgentComplete } from "./AgentComplete";
import { CharacterMarks } from "./CharacterMarks";
import { AnsweredBy, CHIP_TOUCH, FacetAnswers, SMALL_BUTTON } from "./FacetAnswers";
import { ScaleChoice } from "./ScaleChoice";
import { SiteWords } from "./SiteWords";
import { GroupedChips, type GroupedChip, type TagGrouping, useTagGrouping } from "./TagGroups";
import type { Corrections } from "./useCorrections";
import { answerValue } from "./valueAnswer";
import { chipKey, ValueActions } from "./valueActions";
import { ValueMenu, ValueName } from "./ValueMenu";

/** How many more candidates a press of "…" shows. */
const MORE_STEP = 5;

/**
 * Of a facet whose values the work's texts name ([ValueLine] byText): how many more of the
 * likeliest a press of "…" shows, and how many more of those the texts name most (3 times at least).
 */
const MORE_LIKELIEST = 2;
const MORE_NAMED = 2;

/**
 * A FIELD OF THE FORM, in the one pattern every field has: its label with its state's tools, the
 * sources right above the place of answering, then that place — [children]. [corrections] with a
 * [facet] give "✓ all" for every value of it the user has not answered on.
 */
export function FieldBlock({
  field,
  label: name,
  facet,
  corrections,
  tools,
  sources,
  children,
}: {
  /** The key the line of fields leads to it by. */
  field: string;
  label: string;
  facet?: ItemFacet;
  corrections?: Corrections;
  tools?: ReactNode;
  /** In place of the sources shown by default, a row of them with its presses; null when they stand over the group of the field. */
  sources?: ReactNode;
  children: ReactNode;
}) {
  const { t } = useTranslation("correction");
  // The work's values the user has not answered on — not those only offered, nor those it has by a tag under them
  const open = facet?.values.filter((v) => !decided(v) && !v.offered && !v.implied) ?? [];
  // How many "✓ all" is answering on while at work: it stays as pressed till the last is kept
  const [confirming, setConfirming] = useState<number | null>(null);
  const confirmAll = async () => {
    if (!corrections || !facet) return;
    setConfirming(open.length);
    try {
      for (const v of open) await answerValue(corrections, facet.facet, v, true);
    } finally {
      setConfirming(null);
    }
  };
  return (
    <section data-field={field} className="flex scroll-mt-24 flex-col gap-1">
      <div className="flex flex-wrap items-center gap-2 text-xs font-medium text-muted-foreground">
        {name}
        {corrections && !facet?.steps?.length && (open.length > 1 || confirming !== null) && (
          <AsyncButton variant="outline" size="xs" className={cn(SMALL_BUTTON, "text-[11px]")} onClick={confirmAll} title={t("FacetLine.confirmAllHint")}>
            {t("FacetLine.confirmAll", { n: confirming ?? open.length })}
          </AsyncButton>
        )}
        {tools}
      </div>
      {sources === undefined ? facet && <SiteWords facet={facet} /> : sources}
      {children}
    </section>
  );
}

/** A facet of a site, shown as it is, for reading: never answered on. */
export function SiteFacet({ facet: f }: { facet: ItemFacet }) {
  const values = useStableOrder(f.values);
  return (
    <div>
      <div className="mb-1 text-xs text-muted-foreground">{label(f.labelKey)}</div>
      <div className="flex flex-wrap gap-1">
        {values.map((v) => (
          <FacetValue key={v.key} facet={f.facet} value={v} tagLink={f.tags === true} />
        ))}
      </div>
    </div>
  );
}

/**
 * A field of a facet of the work, in the order first shown: the sites' words, the values with their
 * answers, the suggestions, "…" for more candidates of the [item], the search of a value. A press on
 * a site's word opens the search with it typed. A scale is answered on as one, its words no presses. The tags by
 * their groups, the spoilers hidden on a work not [graded] ([useTagGrouping]):
 * from its values, from the sites' words reaching them, from "✓ all".
 */
export function FacetLine({
  facet: f,
  item,
  source,
  corrections,
  suggested = [],
  graded,
  universes,
}: {
  facet: ItemFacet;
  item: ItemRef;
  source: SourceInfo;
  corrections: Corrections;
  suggested?: SuggestedValue[];
  /** The user graded the work: its spoilers are shown as any other tag. */
  graded: boolean;
  /** The work's universes: a tag of another found by its name is said so. */
  universes: string[];
}) {
  const { t } = useTranslation("correction");
  const [search, setSearch] = useState<{ word: string } | null>(null);
  const groups = useTagGroups(f.tags === true);
  const grouping = useTagGrouping(f.tags ? groups.data : undefined, graded);
  // What is hidden behind the eyes leaves the sources and "✓ all" too: the sites' word of a death tells it as well
  const hidden = new Set(grouping ? f.values.filter(grouping.hidden).map((v) => v.key) : []);
  const seen: ItemFacet =
    hidden.size === 0
      ? f
      : {
          ...f,
          values: f.values.filter((v) => !hidden.has(v.key)),
          said: f.said?.map((row) => ({ ...row, words: row.words.filter((w) => !w.reaches?.some((k) => hidden.has(k))) })),
        };
  // A value of this facet alone found by its name, when the facet takes values the user adds
  const own = source.facets.filter((d) => d.key === f.facet && d.editable);
  const addable = own.length > 0 ? { ...source, facets: own } : undefined;
  // A facet of one value that has one: the language of a book, the kind of its universe
  const held = f.single === true && f.values.some((v) => !v.offered && v.corrected !== "REMOVED");
  const scale = (f.steps?.length ?? 0) > 0;
  const name = label(f.labelKey);
  if (scale)
    return (
      <FieldBlock field={f.facet} label={name} facet={f} corrections={corrections}>
        <ScaleChoice facet={f} corrections={corrections} />
      </FieldBlock>
    );
  return (
    <FieldBlock
      field={f.facet}
      label={name}
      facet={seen}
      corrections={corrections}
      sources={<SiteWords facet={seen} targets={addable ? [{ label: name, onWord: (word) => setSearch({ word }) }] : []} />}
      tools={
        // "No other values": the work's values of it all named — the others not offered, rejected for the model; pressed again,
        // taken back; an AI agent's said so, the owner's ✓ by it making it the owner's
        f.completable && (
          <>
            <AsyncButton
              size="xs"
              variant={f.complete ? "secondary" : "ghost"}
              className={SMALL_BUTTON}
              aria-pressed={f.complete === true}
              onClick={() => corrections.setComplete(f.facet, !f.complete)}
              icon={f.complete ? <CheckIcon /> : undefined}
              title={t(f.complete ? "FacetLine.allNamedDone" : "FacetLine.allNamedHint")}
            >
              {t("FacetLine.allNamed")}
            </AsyncButton>
            {f.complete && f.completeSaidBy && <AgentComplete facet={f.facet} agent={f.completeSaidBy} corrections={corrections} />}
          </>
        )
      }
    >
      {/* The tags the work's own text is closest to: a source of the field too, above its values */}
      {f.tags && <TagsByText item={item} facet={f.facet} corrections={corrections} />}
      {/* A facet of one value that has it offers no other: one chosen in its place replaces it. The tags wait for
          their groups: a spoiler is never shown before it is known to be one */}
      {f.tags && groups.isPending ? (
        <Loader2Icon className="size-4 animate-spin text-muted-foreground" />
      ) : (
        <ValueLine item={item} facet={f.facet} values={f.values} suggested={suggested} corrections={corrections} tagLink={f.tags === true} offers={!held} grouping={grouping}>
          {addable && <SearchButton onClick={() => setSearch(search ? null : { word: "" })} title={t(held ? "FacetLine.change" : "FacetLine.search")} />}
        </ValueLine>
      )}
      {search && addable && (
        <AddFacetValue key={search.word} source={addable} tags={f.tags === true} corrections={corrections} word={search.word} universes={universes} onClose={() => setSearch(null)} />
      )}
    </FieldBlock>
  );
}

/** The quiet line before the offers that came after the work was opened. */
export function LaterOffers() {
  const { t } = useTranslation("correction");
  return <hr className="mx-0.5 h-4 w-px self-center border-0 bg-border" title={t("LaterOffers.title")} aria-label={t("LaterOffers.title")} aria-orientation="vertical" />;
}

/** A small 🔍 after a line of values, beside "…": a value found by its name and added. */
export function SearchButton({ onClick, title }: { onClick: () => void; title: string }) {
  return (
    <Button variant="outline" size="xs" className={SMALL_BUTTON} onClick={onClick} title={title} aria-label={title}>
      <SearchIcon className="size-3" />
    </Button>
  );
}

/** A chip of a line of values, by its value's key: the work's value, a suggestion, a candidate "…" showed; of a tag, its group and universe. */
type LineChip = GroupedChip & { value?: FacetValueInfo };

type LineProps = {
  facet: string;
  values: FacetValueInfo[];
  suggested?: SuggestedValue[];
  corrections: Corrections;
  /** The values are normalized tags: their names link to their pages. */
  tagLink?: boolean;
  /** Of the tags, the line shown by their groups, the spoilers behind an eye. */
  grouping?: TagGrouping;
  /** How often the work's texts name a value, when they were counted. */
  mentions?: (key: string) => number | null | undefined;
  /** After the chips: 🔍. */
  children?: ReactNode;
};

/**
 * A LINE OF A FACET'S VALUES: the work's values, the suggested ones and the candidates "…" showed
 * ([item]; none while not [offers]), in the order they were first shown, whichever they were then —
 * a suggestion or a candidate answered on becomes the work's value, or is crossed out, where it
 * stood, the next one staying under the cursor — till the work is opened again ([useStableOrder]);
 * the offers that came after the work was opened after a quiet line; [children] last.
 */
export function ValueLine({ item, byText, offers = true, ...line }: LineProps & { item?: ItemRef; byText?: boolean; offers?: boolean }) {
  if (!item) return <OrderedLine {...line} candidates={[]} />;
  if (line.grouping) return <GroupsWithCandidates {...line} grouping={line.grouping} item={item} offers={offers} />;
  return <LineWithCandidates {...line} item={item} byText={byText} offers={offers} />;
}

/**
 * The line's chips in the order first shown; [more] — "…" — after them, or of the tags by their groups "…" of each
 * group ([moreOf]).
 */
function OrderedLine({
  facet,
  values,
  suggested = [],
  corrections,
  tagLink,
  mentions,
  grouping,
  candidates,
  more,
  moreOf,
  children,
}: LineProps & { candidates: LineChip[]; more?: ReactNode; moreOf?: (group: TagGroupKey) => ReactNode }) {
  const chips: LineChip[] = [
    ...values.map((v) => ({
      key: v.key,
      value: v,
      group: v.group,
      tagUniverses: v.tagUniverses,
      chip: <FacetValue facet={facet} value={v} corrections={corrections} tagLink={tagLink} mentions={mentions?.(v.key)} />,
    })),
    ...suggested.map((v) => ({ key: v.key, chip: <SuggestedChip facet={facet} value={v} corrections={corrections} tagLink={tagLink} /> })),
    ...candidates,
  ];
  // In the order first shown, of the whole line: a value keeps its place in its group as it is answered on
  const ordered = useStableOrder(chips);
  const laterOffers = useLaterOffers(ordered.flatMap((c) => (c.value ? [c.value] : [])));
  if (grouping)
    return (
      <GroupedChips grouping={grouping} ordered={ordered} later={laterOffers} laterMark={<LaterOffers />} moreOf={moreOf}>
        {children}
      </GroupedChips>
    );
  const later = ordered.find((c) => laterOffers.has(c.key))?.key;
  return (
    <div className="flex flex-wrap items-center gap-1">
      {ordered.map((c) => (
        <Fragment key={c.key}>
          {c.key === later && <LaterOffers />}
          {c.chip}
        </Fragment>
      ))}
      {more}
      {children}
    </div>
  );
}

/**
 * The line with "…": each press shows the next [MORE_STEP] likeliest candidates the line does not
 * show yet, dashed, to answer on — one answered on stays where it is, and the next one comes after
 * the rest — until there are none. How many stays while the work is open. Only so many read as are
 * shown — the line's values and those asked for — not every candidate: of the tags, some 8 600,
 * 2.4 MB, read again after every answer, hung an iPad.
 *
 * [byText] — of the characters and the pairings, which the work's texts name: a press shows the next
 * [MORE_LIKELIEST] likeliest and the next [MORE_NAMED] the texts name most of the rest — 3 times at
 * least, with how many — each candidate once. The texts are counted for this alone: no model reads them.
 */
function LineWithCandidates({ item, byText, offers, ...line }: LineProps & { item: ItemRef; byText?: boolean; offers: boolean }) {
  const { t } = useTranslation("correction");
  const queryClient = useQueryClient();
  const { facet } = line;
  const [presses, setPresses] = useState(0);
  const steps: Steps = byText ? { likeliest: MORE_LIKELIEST, named: MORE_NAMED } : { likeliest: MORE_STEP, named: 0 };
  const shown = [...line.values, ...(line.suggested ?? [])];
  const asked = (p: number) => askedOf(shown.length, p, steps, byText === true);
  const now = asked(presses);
  const candidates = useCandidates(item, facet, presses > 0, now.limit, now.named);
  const { more, done } = moreShown(candidates, new Set(shown.map((v) => v.key)), presses, steps, now);
  // The press reads the next ones and shows them once they are there: the button is at work while
  // ITS press is ([AsyncButton]) — never while the candidates are read anew after answers, which
  // waits for the work's chances
  const press = async () => {
    const next = asked(presses + 1);
    await queryClient.fetchQuery(candidatesQuery(item, facet, next.limit, next.named));
    setPresses(presses + 1);
  };
  const title = byText ? t("MoreCandidates.showMoreByText", { likeliest: MORE_LIKELIEST, named: MORE_NAMED }) : t("MoreCandidates.showMore", { count: MORE_STEP });
  const button = offers && !done && <AsyncButton variant="outline" size="xs" className={SMALL_BUTTON} onClick={press} title={title} aria-label={title} icon="…" />;
  return <OrderedLine {...line} candidates={offers ? more.map((c) => candidateChip(line, c)) : []} more={button} />;
}

/**
 * THE TAGS BY THEIR GROUPS WITH "…" OF EACH (owner, 2026-12-12: the rules of the candidates are of the groups, not of
 * all the tags at once): each press of a group's "…" shows the next [MORE_STEP] likeliest of that group the line does
 * not show yet, read of it alone, as [LineWithCandidates] shows them of a whole line; how many of each group stays
 * while the work is open.
 */
function GroupsWithCandidates({ item, offers, grouping, ...line }: LineProps & { item: ItemRef; offers: boolean; grouping: TagGrouping }) {
  const { t } = useTranslation("correction");
  const queryClient = useQueryClient();
  const { facet } = line;
  const [presses, setPresses] = useState<Partial<Record<TagGroupKey, number>>>({});
  const steps: Steps = { likeliest: MORE_STEP, named: 0 };
  const shown = [...line.values, ...(line.suggested ?? [])];
  const groups = grouping.groups.map((g) => g.key);
  // The line's values of the group may be among its candidates: read so many more. A tag is never suggested: the
  // suggestions are of the facets the model does not work out
  const asked = (group: TagGroupKey, p: number) => askedOf(line.values.filter((v) => groupOf(v) === group).length, p, steps, false);
  const read = useQueries({
    queries: groups.map((group) => {
      const now = asked(group, presses[group] ?? 0);
      return { ...candidatesQuery(item, facet, now.limit, undefined, group), enabled: (presses[group] ?? 0) > 0, placeholderData: shownWhileRead(item, facet, now.limit, group) };
    }),
  });
  const keys = new Set(shown.map((v) => v.key));
  const ofGroups = groups.map((group, i) => moreShown(read[i], keys, presses[group] ?? 0, steps, asked(group, presses[group] ?? 0)));
  const press = async (group: TagGroupKey) => {
    const next = asked(group, (presses[group] ?? 0) + 1);
    await queryClient.fetchQuery(candidatesQuery(item, facet, next.limit, undefined, group));
    setPresses((was) => ({ ...was, [group]: (was[group] ?? 0) + 1 }));
  };
  const title = t("MoreCandidates.showMore", { count: MORE_STEP });
  const moreOf = (group: TagGroupKey) =>
    offers && !ofGroups[groups.indexOf(group)]?.done && <AsyncButton variant="outline" size="xs" className={SMALL_BUTTON} onClick={() => press(group)} title={title} aria-label={title} icon="…" />;
  const more = offers ? ofGroups.flatMap((g) => g.more).map((c) => candidateChip(line, c)) : [];
  return <OrderedLine {...line} grouping={grouping} candidates={more} moreOf={moreOf} />;
}

/** How many more a press of "…" shows: of the likeliest, and of the most named by the work's texts (3 times at least). */
type Steps = { likeliest: number; named: number };

/**
 * What a line showing [shown] values asks of the candidates after [presses] presses of its "…": so many more, as the
 * line's values may be among them — of those the texts name most too, when [byText].
 */
function askedOf(shown: number, presses: number, steps: Steps, byText: boolean) {
  return { limit: shown + steps.likeliest * presses, named: byText ? shown + steps.named * presses : undefined };
}

/**
 * Of the candidates [read] — so many asked ([now]) after [presses] presses — those "…" shows that the line does not
 * ([keys]), and whether there are no more: fewer read than asked for.
 */
function moreShown(
  read: { data?: Candidate[]; isError: boolean; isPlaceholderData: boolean },
  keys: ReadonlySet<string>,
  presses: number,
  steps: Steps,
  now: { limit: number; named?: number },
) {
  const all = read.isError ? [] : (read.data ?? []);
  const likeliest = all.filter((c) => c.named !== true);
  const named = all.filter((c) => c.named === true);
  const rest = likeliest.filter((c) => !keys.has(c.key));
  const restNamed = named.filter((c) => !keys.has(c.key));
  const settled = read.data !== undefined && !read.isPlaceholderData;
  const done =
    read.isError ||
    (settled &&
      likeliest.length < now.limit &&
      rest.length <= steps.likeliest * presses &&
      (now.named === undefined || (named.length < now.named && restNamed.length <= steps.named * presses)));
  return { more: [...rest.slice(0, steps.likeliest * presses), ...restNamed.slice(0, steps.named * presses)], done };
}

/** A candidate "…" showed as a chip of the [line], dashed: the most named by the work's texts with how many times. */
function candidateChip({ facet, corrections, tagLink }: LineProps, c: Candidate): LineChip {
  return {
    key: c.key,
    group: c.group,
    tagUniverses: c.tagUniverses,
    chip: (
      <FacetValue
        facet={facet}
        value={{ key: c.key, tag: c.tag, universe: c.universe, character: c.character, pairing: c.pairing, name: c.name, nameKey: c.nameKey, chance: c.chance ?? undefined, offered: true }}
        corrections={corrections}
        tagLink={tagLink}
        mentions={c.named === true ? c.mentions : undefined}
      />
    ),
  };
}

/** The keys of the titles of a value by the user's answer on it, translated at render. */
const CORRECTED_TITLE = {
  ADDED: "FacetValue.added",
  CONFIRMED: "FacetValue.confirmed",
  REMOVED: "FacetValue.removed",
} as const satisfies Record<NonNullable<FacetValueInfo["corrected"]>, string>;

/**
 * A value of the work's facet, its state told by its look and an icon, never by colour alone:
 *
 * - the user's — confirmed or added: filled, a ✓ before the name, no chance; the word taken back
 *   by the button shown when pointed at;
 * - not answered on: outlined on white, the model's chance in small print, ✓ ✕; dashed when only
 *   offered, not the work's yet;
 * - taken away by the user: faded, crossed out, ↺.
 *
 * A value of a facet of the site ([corrections] not given) has no answers.
 */
export function FacetValue({
  facet,
  value,
  corrections,
  tagLink,
  mentions,
}: {
  facet: string;
  value: FacetValueInfo;
  corrections?: Corrections;
  /** A normalized tag: its name links to its page on the screen of the tags. */
  tagLink?: boolean;
  /** How often the work's texts name it, when they were counted. */
  mentions?: number | null;
}) {
  const { t } = useTranslation("correction");
  const actions = useContext(ValueActions);
  const mine = value.corrected === "CONFIRMED" || value.corrected === "ADDED";
  const removed = value.corrected === "REMOVED";
  const open = corrections && !value.corrected;
  const name = tagLink ? <TagNameLink tag={value.key}>{valueName(value)}</TagNameLink> : valueName(value);
  const key = chipKey(facet, value.key);
  const asked = { facet, value: value.key, name: valueName(value), summary: value.description ?? undefined, sites: value.sites?.map(sourceShort).join(", ") };
  return (
    <Badge
      variant="outline"
      data-value={key}
      className={cn(
        "group pr-0.5 font-normal",
        CHIP_TOUCH,
        actions?.revealed === key && "ring-2 ring-primary",
        mine && "border-yes/50 bg-yes/15 text-foreground",
        removed && "border-dashed text-muted-foreground opacity-70",
        open && "bg-background",
        open && unlikely(value) && "border-maybe/60",
        // Only offered, not the work's yet: dashed, as a suggestion
        open && value.offered && "border-dashed",
        !corrections && "bg-muted/40",
      )}
      // What the catalogue says of a universe or a character first: the name alone may be of several; of a character,
      // the characters merged into it, shown as it
      title={
        [
          value.description,
          value.merged?.length ? t("FacetValue.merged", { names: value.merged.map((m) => m.name).join(", ") }) : undefined,
          value.corrected ? t(CORRECTED_TITLE[value.corrected]) : value.implied ? t("FacetValue.implied") : undefined,
        ]
          .filter(Boolean)
          .join("\n") || undefined
      }
    >
      {mine && <CheckIcon className="size-3 text-yes" aria-label={t("FacetValue.yourAnswerYes")} />}
      {/* Given by a tag under it: marked as such, not by a chance of its own */}
      {value.implied && !value.corrected && <span className="text-muted-foreground" role="img" aria-label={t("FacetValue.fromSubtag")}>↑</span>}
      <span className={cn(removed && "line-through")}>
        {actions && corrections ? (
          <ValueName asked={asked} corrections={corrections} tag={tagLink === true} shown={value}>
            {name}
          </ValueName>
        ) : (
          name
        )}
      </span>
      <CharacterMarks facet={facet} value={value} />
      {value.corrected && value.saidBy && <AnsweredBy agent={value.saidBy} />}
      <ChanceMark value={value} facet={facet} />
      {mentions != null && mentions > 0 && (
        <span className="text-[10px] text-muted-foreground tabular-nums" title={t("FacetValue.mentions", { n: mentions })}>
          {mentions}×
        </span>
      )}
      {corrections && <FacetAnswers facet={facet} value={value} corrections={corrections} />}
      {actions && corrections && <ValueMenu asked={asked} corrections={corrections} tag={tagLink === true} shown={value} />}
    </Badge>
  );
}
