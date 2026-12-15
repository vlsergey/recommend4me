import { forwardRef, memo } from "react";
import type { Grade } from "@/api/client";
import { ago } from "@/i18n/format";
import { valueName } from "@/i18n/label";
import { SearchJudge } from "@/search/SearchJudge";
import { cardFacets } from "./cardFacets";
import type { ItemViewProps } from "./ItemCard";
import {
  Cover,
  InterestButtons,
  NumberLine,
  PreviousRating,
  RatingButtons,
  ScoreBadge,
  SearchMatchLine,
  SignalBadges,
  SiteBadges,
} from "./pieces";

/**
 * A work in the compact list: more works on a screen, for going through many quickly. On a
 * phone the grades go under the work, on a line of their own; there is no room for them beside it.
 */
export const ItemRow = memo(
  forwardRef<HTMLElement, ItemViewProps>(function ItemRow({ type, summary, place, index, scale, onOpen, onSelect, onRate, onInterest, onJudge }, ref) {
  // Of a card whose facets are not read yet ([CardPart]), none yet
  const facetLine = cardFacets(type, summary)
    .flatMap((f) => f.values.filter((v) => v.corrected !== "REMOVED").map(valueName))
    .join(" · ");
  return (
    // biome-ignore lint/a11y/useKeyWithClickEvents: the board's own keys open the selected work, Enter or Space (ItemBoard)
    <article
      ref={ref}
      onClick={() => onOpen(index)}
      onMouseEnter={() => onSelect(index)}
      className="flex cursor-pointer flex-wrap items-center gap-2 rounded-lg border bg-card p-2 transition-colors hover:bg-muted/50 data-selected:ring-2 data-selected:ring-primary md:flex-nowrap md:gap-3"
    >
      <Cover typeId={type.id} summary={summary} className="aspect-[2/1] w-28 shrink-0 rounded-md md:w-40" />
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-x-2 gap-y-1 md:flex-nowrap">
          <SiteBadges type={type} summary={summary} className="shrink-0" />
          {/* On a phone the title has a line of its own, above the badges */}
          <h3 className="order-first min-w-0 basis-full truncate font-semibold md:order-none md:basis-auto">{summary.title}</h3>
          {summary.version && <span className="shrink-0 text-sm text-muted-foreground">{summary.version}</span>}
        </div>
        <div className="mt-1 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
          <span title={summary.updatedAt}>{ago(summary.updatedAt)}</span>
          <NumberLine type={type} summary={summary} />
          <PreviousRating type={type} summary={summary} />
          <SignalBadges source={type.sources.find((s) => s.id === summary.source)} signals={summary.signals} />
        </div>
        {summary.searchMatch ? (
          <SearchMatchLine match={place ?? summary.searchMatch} className="mt-1 line-clamp-2" />
        ) : (
          facetLine && <div className="mt-1 hidden truncate text-xs text-muted-foreground/80 sm:block">{facetLine}</div>
        )}
        {/* Judged by what it was found by: not without it */}
        {onJudge && summary.searchMatch && <SearchJudge value={summary.searchFit} onJudge={(fit) => onJudge(summary, fit)} />}
      </div>
      <ScoreBadge scale={scale} summary={summary} />
      <InterestButtons type={type.id} summary={summary} onMark={(level) => onInterest(summary, level)} className="shrink-0" />
      <RatingButtons
        type={type}
        scale={scale}
        value={summary.grade as Grade | undefined}
        onRate={(grade) => onRate(summary, grade)}
        size="sm"
        disabled={summary.partial === "SITES"}
        className="w-full shrink-0 md:w-80"
      />
    </article>
  );
  }),
);
