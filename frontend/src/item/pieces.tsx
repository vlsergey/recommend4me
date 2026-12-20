import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import type { TFunction } from "i18next";
import { CheckIcon, StarIcon } from "lucide-react";
import { Trans, useTranslation } from "react-i18next";
import {
  api,
  pictureSrc,
  unwrap,
  type ContentTypeInfo,
  type FacetValueInfo,
  type Grade,
  type ItemFacet,
  type ItemSummary,
  type SearchMatch,
  type SignalInfo,
  type SourceInfo,
} from "@/api/client";
import { Badge } from "@/components/ui/badge";
import { AsyncButton } from "@/components/AsyncButton";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";
import { ALL_GRADES, gradeLabel, interestHint, typeIcon } from "@/contenttype/types";
import { shownChance, unlikely } from "@/facet/FacetValueMarks";
import { compact, numberShown, percent, score } from "@/i18n/format";
import { label, sourceShort, sourceTitle, valueName } from "@/i18n/label";
import { placeName } from "@/part/place";
import type { ModelScale } from "@/model/useModel";
import { cn } from "@/lib/utils";
import { TagNameLink } from "@/tag/TagNameLink";
import { FITTING, FITTING_POLL_MS } from "./useHeldOut";

/** Keys 1..5 give that grade. */
export const KEY_GRADES: Record<string, Grade> = { "1": 1, "2": 2, "3": 3, "4": 4, "5": 5 };

/**
 * One colour per grade, red to green. The chosen one is IMPORTANT (`!`): the outline button
 * paints its own background in the dark theme (`dark:bg-input/30`), a variant that outranks a
 * plain class, and the chosen grade looked exactly like the others there.
 */
const ACTIVE: Record<Grade, string> = {
  1: "bg-grade-1! text-white! border-grade-1! hover:bg-grade-1/90!",
  2: "bg-grade-2! text-black! border-grade-2! hover:bg-grade-2/90!",
  3: "bg-grade-3! text-black! border-grade-3! hover:bg-grade-3/90!",
  4: "bg-grade-4! text-black! border-grade-4! hover:bg-grade-4/90!",
  5: "bg-grade-5! text-white! border-grade-5! hover:bg-grade-5/90!",
};

const HOVER: Record<Grade, string> = {
  1: "hover:border-grade-1 hover:text-grade-1",
  2: "hover:border-grade-2 hover:text-grade-2",
  3: "hover:border-grade-3 hover:text-grade-3",
  4: "hover:border-grade-4 hover:text-grade-4",
  5: "hover:border-grade-5 hover:text-grade-5",
};

export const GRADE_TEXT: Record<Grade, string> = {
  1: "text-grade-1",
  2: "text-grade-2",
  3: "text-grade-3",
  4: "text-grade-4",
  5: "text-grade-5",
};

/**
 * The five grades; pressing the chosen one again takes the grade back. [labels] adds the
 * content type's words to the digits where there is room (the item dialog), cards show digits only.
 * A grade pressed is at work till [onRate]'s promise settles: that button alone ([AsyncButton]).
 */
export function RatingButtons({
  type,
  scale,
  value,
  onRate,
  size = "default",
  labels = false,
  earlier,
  disabled,
  className,
}: {
  type: ContentTypeInfo;
  /** The scale of the model, read once by what shows the work ([useModelScale]). */
  scale: ModelScale;
  value?: Grade;
  onRate: (grade: Grade | null) => unknown;
  size?: "sm" | "default" | "lg";
  labels?: boolean;
  /** The grade of an earlier version, of a work whose new one is not graded yet: outlined on its button. */
  earlier?: { grade: Grade; version?: string };
  /** Of a card whose grade is not read yet ([CardPart] SITES): no grade to show, none to take back. */
  disabled?: boolean;
  className?: string;
}) {
  const { t } = useTranslation("item");
  const ladder = scale.ladder;
  return (
    <div className={cn("grid grid-cols-5 gap-1", className)}>
      {ALL_GRADES.map((g) => (
        <Tooltip key={g}>
          <TooltipTrigger
            render={
              <AsyncButton
                variant="outline"
                size={size}
                className={cn("w-full min-w-0 px-1", value === g ? ACTIVE[g] : HOVER[g], value !== g && earlier?.grade === g && cn("border-2 border-dashed", GRADE_TEXT[g]))}
                disabled={disabled}
                onClick={() => onRate(value === g ? null : g)}
              />
            }
          >
            <span className="font-semibold tabular-nums">{g}</span>
            {/* A phone has room for the digits only: a cut word says nothing */}
            {labels && <span className="hidden truncate text-xs font-normal sm:inline">{gradeLabel(type.id, g)}</span>}
            {/* Where the grade stands on the scale the predictions are shown on */}
            {labels && ladder[g] !== undefined && (
              <span className="inline-flex shrink-0 items-center gap-0.5 text-xs font-normal tabular-nums opacity-70">
                <StarIcon className="size-3 fill-current" />
                {score(ladder[g])}
              </span>
            )}
          </TooltipTrigger>
          <TooltipContent>
            {value === g ? t("RatingButtons.takeBack") : gradeLabel(type.id, g)}
            {value !== g && ladder[g] !== undefined && ` ${t("RatingButtons.onScale", { score: score(ladder[g]) })}`} ·{" "}
            <Trans t={t} i18nKey="RatingButtons.key" values={{ grade: g }} components={{ kbd: <kbd className="font-mono" /> }} />
            {value !== g && earlier?.grade === g && ` · ${t("PreviousRating.title", { version: earlier.version ?? "", grade: gradeLabel(type.id, g) })}`}
          </TooltipContent>
        </Tooltip>
      ))}
    </div>
  );
}

/** The levels of interest as the buttons stand: interesting, neutral in the middle, not interesting. */
const INTEREST_SHOWN = [
  { level: 3, face: "🤔", word: "interesting", tone: "emerald-600" },
  { level: 2, face: "😐", word: "neutral", tone: "slate-500" },
  { level: 1, face: "🥱", word: "dull", tone: "grade-1" },
] as const;

/** The classes of a button of interest by its tone, pressed or not: whole names, for Tailwind to find them. */
const INTEREST_TONE: Record<(typeof INTEREST_SHOWN)[number]["tone"], { pressed: string; free: string }> = {
  "emerald-600": { pressed: "border-emerald-600! bg-emerald-600! text-white! hover:bg-emerald-600/90!", free: "hover:border-emerald-600 hover:text-emerald-600" },
  "slate-500": { pressed: "border-slate-500! bg-slate-500! text-white! hover:bg-slate-500/90!", free: "hover:border-slate-500 hover:text-slate-500" },
  "grade-1": { pressed: "border-grade-1! bg-grade-1! text-white! hover:bg-grade-1/90!", free: "hover:border-grade-1 hover:text-grade-1" },
};

/**
 * Whether the work is interesting at all — beside how good it is: the user's level, of three (owner, 2026-12-14),
 * pressed again to take it back; without one where the model places the work, 0 not interesting, 1 interesting. A
 * grade says nothing of it (owner, 2026-11-29). Its hints worded by the content type: a book is read, a game played.
 */
export function InterestButtons({
  type,
  summary,
  onMark,
  size = "sm",
  labels = false,
  className,
}: {
  /** The content type's id, whose words the hints are. */
  type: string;
  summary: ItemSummary;
  /**
   * The user's level given — null taken back —, by what shows the work ([useMarkInterest], one for every card of a
   * list); settled as it is kept, a failure told by it.
   */
  onMark: (level: number | null) => Promise<unknown>;
  size?: "sm" | "default" | "lg";
  /** The words beside the faces, where there is room. */
  labels?: boolean;
  className?: string;
}) {
  const { t } = useTranslation("item");
  const modelled = summary.interest == null ? summary.modelInterest : undefined;
  // The user's mark not read yet: nothing to show, nothing to take back
  const unread = summary.partial === "SITES";
  // At work while its own press is: the face gives way to a spinner
  const press = (level: number) => () => onMark(summary.interest === level ? null : level);
  return (
    <div className={cn("flex items-center gap-1", className)}>
      {INTEREST_SHOWN.map(({ level, face, word, tone }) => (
        <Tooltip key={level}>
          <TooltipTrigger
            render={
              <AsyncButton
                variant="outline"
                size={size}
                aria-pressed={summary.interest === level}
                aria-label={t(`InterestButtons.${word}`)}
                disabled={unread}
                className={cn("min-w-0 px-2", summary.interest === level ? INTEREST_TONE[tone].pressed : INTEREST_TONE[tone].free)}
                onClick={press(level)}
                icon={<span>{face}</span>}
              />
            }
          >
            {/* Not a thumb: a thumb says liked or not, and interest is another thing */}
            {labels && <span>{t(`InterestButtons.${word}`)}</span>}
          </TooltipTrigger>
          <TooltipContent>
            {summary.interest === level ? t("InterestButtons.takeBack", { level: t(`InterestButtons.${word}`) }) : interestHint(type, level)}
          </TooltipContent>
        </Tooltip>
      ))}
      {modelled != null && (
        <Tooltip>
          <TooltipTrigger render={<span className="text-xs text-muted-foreground tabular-nums" />}>{percent(modelled)}</TooltipTrigger>
          <TooltipContent>{t("InterestButtons.model", { interest: percent(modelled) })}</TooltipContent>
        </Tooltip>
      )}
    </div>
  );
}

const TONE: Record<Grade, string> = {
  1: "bg-grade-1 text-white",
  2: "bg-grade-2 text-black",
  3: "bg-grade-3 text-black",
  4: "bg-grade-4 text-black",
  5: "bg-grade-5 text-white",
};

/** Colour of a score: that of the grade whose place on the user's scale is nearest; evenly spread before training. */
export function scoreTone(value: number, ladder: Partial<Record<Grade, number>>): string {
  const places = ALL_GRADES.map((g) => [g, ladder[g] ?? ((g - 1) * 10) / (ALL_GRADES.length - 1)] as const);
  const nearest = places.reduce((a, b) => (Math.abs(b[1] - value) < Math.abs(a[1] - value) ? b : a));
  return TONE[nearest[0]];
}

/** A score shown on 0..10: above it the scale goes on, and the badge says so; below it is simply 0. */
export function shownScore(value: number): string {
  if (value > 10) return "10+";
  return score(Math.max(0, value));
}

export function ScoreBadge({ scale, summary, className }: { scale: ModelScale; summary: ItemSummary; className?: string }) {
  const { t } = useTranslation("item");
  const p = summary.prediction;
  const { ladder, unmeasured } = scale;
  // A model of too few grades to be measured: its number a guess, shown so (#61)
  return (
    <Tooltip>
      <TooltipTrigger
        render={
          <span
            className={cn(
              "inline-flex h-7 min-w-14 items-center justify-center gap-1 rounded-full px-2 text-sm font-semibold tabular-nums shadow-sm",
              p && !unmeasured ? scoreTone(p.score, ladder) : "bg-background/80 text-muted-foreground",
              className,
            )}
          />
        }
      >
        <StarIcon className="size-3.5 fill-current" />
        {p ? `${unmeasured ? "≈" : ""}${shownScore(p.score)}` : "—"}
      </TooltipTrigger>
      <TooltipContent>
        {summary.heldOut ? (
          // A graded work: what the model that had not seen it says, and why — the model of every grade learnt it
          <div className="flex w-56 flex-col">
            <div className="font-semibold">{t("ScoreBadge.heldOut", { score: shownScore(summary.heldOut.score) })}</div>
            <ScoreWhy summary={summary} />
          </div>
        ) : p ? (
          <div className="flex w-56 flex-col">
            <div className="font-semibold">{t("ScoreBadge.place", { score: shownScore(p.score) })}</div>
            {unmeasured && <div className="text-xs">{t("ScoreBadge.unmeasured")}</div>}
            <ScoreWhy summary={summary} />
          </div>
        ) : (
          t("ScoreBadge.noPrediction")
        )}
      </TooltipContent>
    </Tooltip>
  );
}

/** How many parts of the explanation a score's tooltip names. */
const WHY_PARTS = 3;

/** Why in short, in a score's tooltip: the parts that move the work most; asked when the tooltip opens. */
function ScoreWhy({ summary }: { summary: ItemSummary }) {
  const { t } = useTranslation("item");
  const why = useQuery({
    queryKey: ["explanation", summary.source, summary.item],
    queryFn: async () => {
      const result = await api.GET("/api/items/{source}/{item}/explanation", { params: { path: { source: summary.source, item: summary.item } } });
      // A graded work's model that had not seen it, being fitted in the queue
      if (result.response.status === 202) return FITTING;
      return unwrap(result);
    },
    refetchInterval: (query) => (query.state.data === FITTING ? FITTING_POLL_MS : false),
  });
  if (why.isLoading || why.data === FITTING) return <div className="opacity-70">{t("ScoreWhy.loading")}</div>;
  const parts = (why.data ?? []).slice(0, WHY_PARTS);
  if (parts.length === 0) return null;
  return (
    <ul className="mt-1">
      {parts.map((g) => (
        <li key={g.part} className="flex justify-between gap-3">
          <span className="min-w-0 truncate">{label(g.labelKey)}</span>
          <span className="tabular-nums">
            {g.contribution > 0 ? "+" : ""}
            {g.contribution.toFixed(1)}
          </span>
        </li>
      ))}
    </ul>
  );
}

const CORRECTED_NOTE = {
  ADDED: "FacetBadges.added",
  CONFIRMED: "FacetBadges.confirmed",
  REMOVED: "FacetBadges.removed",
} as const satisfies Record<NonNullable<FacetValueInfo["corrected"]>, string>;

/** The title of a value's chip on a card: its facet, the user's word or the model's chance, and whether the model gave it. */
function facetValueTitle(t: TFunction<"item">, facet: ItemFacet, value: FacetValueInfo): string {
  const chance = shownChance(value);
  return (
    label(facet.labelKey) +
    (value.corrected ? ` · ${t(CORRECTED_NOTE[value.corrected])}` : "") +
    (chance !== undefined ? ` · ${t("FacetBadges.chance", { chance: percent(chance) })}` : "") +
    (unlikely(value) ? ` — ${t("FacetBadges.unlikely")}` : "") +
    (value.inferred ? ` · ${t("FacetBadges.inferred")}` : "") +
    (value.draftedFrom != null && !value.corrected ? ` · ${t("FacetBadges.drafted", { from: value.draftedFrom })}` : "") +
    (value.implied ? ` · ${t("FacetBadges.implied")}` : "") +
    (value.fromSite && !value.corrected ? ` · ${t("FacetBadges.fromSite")}` : "") +
    (value.offered ? ` — ${t("FacetBadges.offered")}` : "")
  );
}

/**
 * A value the work's chips show: not one only offered to answer on — not the work's — but the site's
 * own the model doubts, which stays: the site's word is never hidden.
 */
export function shownOnCard(value: FacetValueInfo): boolean {
  return !value.offered || value.fromSite === true;
}

/**
 * The facets shown on a card, value by value ([shownOnCard]); a value the user took away is crossed
 * out, one the user confirmed or added is filled with a ✓, one the model more likely says no to is
 * amber-edged, and one of the site's the model doubts — not the work's until the user confirms it —
 * dashed and faded. [limit] cuts the list, the rest go into "+N" with their names in its title.
 */
export function FacetBadges({ facets, limit, className }: { facets: ItemFacet[]; limit?: number; className?: string }) {
  const { t } = useTranslation("item");
  const values = facets.flatMap((f) => f.values.filter(shownOnCard).map((v) => ({ facet: f, value: v })));
  const shown = limit === undefined ? values : values.slice(0, limit);
  const rest = values.slice(shown.length);
  if (values.length === 0) return null;
  return (
    <div className={cn("flex flex-wrap gap-1", className)}>
      {shown.map(({ facet, value }) => (
        <Badge
          key={`${facet.facet}=${value.key}`}
          variant="secondary"
          className={cn(
            "font-normal",
            value.corrected === "REMOVED" && "text-muted-foreground line-through",
            (value.corrected === "ADDED" || value.corrected === "CONFIRMED") && "border-yes/50 bg-yes/15",
            unlikely(value) && "border-maybe/60",
            value.offered && "border-dashed text-muted-foreground",
          )}
          title={facetValueTitle(t, facet, value)}
        >
          {(value.corrected === "ADDED" || value.corrected === "CONFIRMED") && <CheckIcon className="size-3 text-yes" />}
          {facet.tags ? <TagNameLink tag={value.key}>{valueName(value)}</TagNameLink> : valueName(value)}
        </Badge>
      ))}
      {rest.length > 0 && (
        <Badge variant="outline" className="font-normal text-muted-foreground" title={rest.map((r) => valueName(r.value)).join(", ")}>
          +{rest.length}
        </Badge>
      )}
    </div>
  );
}

/** The values of a yes/no signal: the signal's name says it all. */
const FLAG = new Set(["", "true", "1", "yes"]);

/**
 * "Liked", "Shelf: reading", "Reaction: funny, sad" — a signal and its values with the names
 * its source gives them; a value may be several joined by ",", a yes/no one shows the name only.
 */
function signalLabel(info: SignalInfo | undefined, key: string, value: string): string {
  const name = info ? label(info.labelKey) : key;
  const values = value
    .split(",")
    .map((v) => v.trim())
    .filter((v) => !FLAG.has(v))
    .map((v) => {
      const nameKey = info?.values[v];
      return nameKey ? label(nameKey) : v;
    });
  return values.length === 0 ? name : `${name}: ${values.join(", ")}`;
}

/** The user's own actions on the site: liked it, put it on a shelf. */
export function SignalBadges({ source, signals, className }: { source?: SourceInfo; signals?: Record<string, string>; className?: string }) {
  const { t } = useTranslation("item");
  const entries = Object.entries(signals ?? {});
  if (entries.length === 0) return null;
  return (
    <span className={cn("inline-flex flex-wrap gap-1", className)}>
      {entries.map(([key, value]) => (
        <Badge key={key} variant="outline" className="border-primary/40 font-normal" title={t("SignalBadges.title")}>
          {signalLabel(source?.signals.find((s) => s.key === key), key, value)}
        </Badge>
      ))}
    </span>
  );
}

/**
 * The sites of the work, when its content type has several: the one the card shows first, the others
 * fainter after it, each a link to the work's page there.
 */
export function SiteBadges({ type, summary, className, badgeClassName }: { type: ContentTypeInfo; summary: ItemSummary; className?: string; badgeClassName?: string }) {
  // The sites' addresses not read yet ([CardPart] SITES): none to link to
  if (type.sources.length < 2 || summary.url === undefined) return null;
  return <SiteLinks sites={[{ ...summary, url: summary.url }, ...(summary.linked ?? [])]} className={className} badgeClassName={badgeClassName} />;
}

/** The sites of a work, each a link to the work's page there opened in a new tab: the first as it is, the others fainter. */
export function SiteLinks({
  sites,
  className,
  badgeClassName,
}: {
  sites: { source: string; item: number; title: string; url: string }[];
  className?: string;
  badgeClassName?: string;
}) {
  return (
    <span className={cn("flex flex-wrap gap-1", className)}>
      {sites.map((site, i) => (
        <Badge
          key={`${site.source}/${site.item}`}
          variant="outline"
          render={<a href={site.url} target="_blank" rel="noreferrer" onClick={(e) => e.stopPropagation()} />}
          title={`${sourceTitle(site.source)}: ${site.title}`}
          className={cn("font-normal", badgeClassName, i > 0 && "opacity-70 hover:opacity-100")}
        >
          {sourceShort(site.source)}
        </Badge>
      ))}
    </span>
  );
}

/**
 * The numbers of a card with the labels its source gives them: "likes 1.2K". A yes or a no (`yesNo`) is told by its
 * yes alone, its label without a number ("comments closed"), of a work some of whose sites say yes with how many: its
 * no, the rule, is not shown (owner, 2026-12-09: "too rare a case").
 */
export function NumberLine({ type, summary, limit = 3 }: { type: ContentTypeInfo; summary: ItemSummary; limit?: number }) {
  const declared = type.sources.find((s) => s.id === summary.source)?.numbers ?? [];
  const infoOf = (key: string) => declared.find((n) => n.key === key);
  const numberLabel = (key: string) => {
    const labelKey = infoOf(key)?.labelKey;
    return labelKey ? label(labelKey) : key;
  };
  const entries = Object.entries(summary.numbers)
    .filter(([key, value]) => !(infoOf(key)?.yesNo && value <= 0))
    .slice(0, limit);
  return (
    <>
      {entries.map(([key, value]) => {
        const yesNo = infoOf(key)?.yesNo ?? false;
        return (
          <span key={key} className="whitespace-nowrap" title={`${numberLabel(key)}: ${numberShown(value, yesNo)}`}>
            <span className="text-muted-foreground/80">{numberLabel(key)}</span>
            {!yesNo ? ` ${compact(value)}` : value < 1 && ` ${numberShown(value, yesNo)}`}
          </span>
        );
      })}
    </>
  );
}

/**
 * What a search found in the work: the field, and the piece of its text with the words found
 * marked; found by meaning alone, the phrase of the field nearest by meaning.
 */
export function SearchMatchLine({ match, className }: { match: SearchMatch; className?: string }) {
  const { t } = useTranslation("item");
  // Each piece by where it starts in the text: the pieces follow each other, no two start alike
  const parts: { start: number; text: string; found: boolean }[] = [];
  let at = 0;
  [...match.highlights]
    .sort((a, b) => a.start - b.start)
    .forEach(({ start, end }) => {
      if (start < at) return;
      if (start > at) parts.push({ start: at, text: match.text.slice(at, start), found: false });
      parts.push({ start, text: match.text.slice(start, end), found: true });
      at = end;
    });
  if (at < match.text.length) parts.push({ start: at, text: match.text.slice(at), found: false });
  const field = placeName(match);
  return (
    <p className={cn("text-xs leading-snug text-muted-foreground", className)}>
      <span className="font-medium text-foreground/70">{match.byMeaning ? t("SearchMatchLine.byMeaning", { field }) : field}: </span>
      {parts.map((p) =>
        p.found ? (
          <mark key={p.start} className="rounded-sm bg-maybe/35 px-0.5 text-foreground">
            {p.text}
          </mark>
        ) : (
          <span key={p.start}>{p.text}</span>
        ),
      )}
    </p>
  );
}

/** The grade of an earlier version, when the current one is not graded yet or differs. */
export function PreviousRating({ type, summary }: { type: ContentTypeInfo; summary: ItemSummary }) {
  const { t } = useTranslation("item");
  if (summary.updatedAfterRating) return <Badge variant="outline" className="text-primary">{t("RatingButtons.updated")}</Badge>;
  const g = summary.previousGrade as Grade | undefined;
  if (!g) return null;
  return (
    <Badge
      variant="outline"
      className={GRADE_TEXT[g]}
      title={t("PreviousRating.title", { version: summary.previousGradeVersion ?? "", grade: gradeLabel(type.id, g) })}
    >
      {t("PreviousRating.label", { grade: gradeLabel(type.id, g) })}
    </Badge>
  );
}

/** The cover of the work, whichever of its sites has it — the preview, or the original where [full] — or the type's icon when there is none. */
export function Cover({
  typeId,
  summary,
  className,
  full = false,
}: {
  typeId: string;
  summary: ItemSummary;
  className?: string;
  full?: boolean;
}) {
  const [failed, setFailed] = useState(false);
  if (!summary.cover || failed) {
    const Icon = typeIcon(typeId);
    return (
      <div className={cn("flex items-center justify-center bg-muted text-muted-foreground", className)}>
        <Icon className="size-10 opacity-40" />
      </div>
    );
  }
  return (
    <img
      src={pictureSrc(summary.cover, 0, full)}
      alt=""
      loading="lazy"
      decoding="async"
      referrerPolicy="no-referrer"
      onError={() => setFailed(true)}
      className={cn("bg-muted object-cover", className)}
    />
  );
}
