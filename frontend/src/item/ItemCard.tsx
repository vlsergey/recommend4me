import { forwardRef, memo } from "react";
import type { ContentTypeInfo, Grade, ItemSummary, SearchFit, SearchMatch } from "@/api/client";
import { ago } from "@/i18n/format";
import type { ModelScale } from "@/model/useModel";
import { SearchJudge } from "@/search/SearchJudge";
import { cardFacets } from "./cardFacets";
import {
  Cover,
  FacetBadges,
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
 * A work of the list as the board draws it (#80): every prop the same from one drawing of the board to the next but
 * the work's own — the handlers the board's, told the work or its place —, so a card is drawn again only when its work
 * changes. Which one is selected is no prop: the board marks the card (`data-selected`), a hover drawing nothing.
 */
export type ItemViewProps = {
  type: ContentTypeInfo;
  summary: ItemSummary;
  /** Where the line searched for is said in the work, shown in place of its passage once found ([useSearchPlaces]). */
  place?: SearchMatch;
  /** The work's place in the list, told to [onOpen] and [onSelect]. */
  index: number;
  /** The scale of the model, read once by the board. */
  scale: ModelScale;
  onOpen: (index: number) => void;
  onSelect: (index: number) => void;
  onRate: (summary: ItemSummary, grade: Grade | null) => unknown;
  onInterest: (summary: ItemSummary, level: number | null) => Promise<unknown>;
  /** Found by a search: the user's word on whether it answers the line. */
  onJudge?: (summary: ItemSummary, fit: SearchFit | null) => Promise<unknown>;
};

const SHOWN_FACET_VALUES = 8;

/** A work in the grid: the cover first, as the sites show their banners, with the answer under it. */
export const ItemCard = memo(
  forwardRef<HTMLElement, ItemViewProps>(function ItemCard({ type, summary, place, index, scale, onOpen, onSelect, onRate, onInterest, onJudge }, ref) {
  return (
    // biome-ignore lint/a11y/useKeyWithClickEvents: the board's own keys open the selected work, Enter or Space (ItemBoard)
    <article
      ref={ref}
      onClick={() => onOpen(index)}
      onMouseEnter={() => onSelect(index)}
      className="group flex cursor-pointer flex-col overflow-hidden rounded-xl border bg-card text-card-foreground shadow-xs transition-all hover:shadow-md data-selected:ring-2 data-selected:ring-primary data-selected:ring-offset-2 data-selected:ring-offset-background"
    >
      <div className="relative aspect-[2/1] overflow-hidden">
        <Cover typeId={type.id} summary={summary} className="size-full transition-transform duration-300 group-hover:scale-[1.03]" />
        <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/85 via-black/20 to-transparent" />
        <SiteBadges type={type} summary={summary} className="absolute top-2 right-16 left-2" badgeClassName="border-0 bg-background/85 text-foreground shadow-sm" />
        <ScoreBadge scale={scale} summary={summary} className="absolute top-2 right-2" />
        <div className="absolute inset-x-0 bottom-0 p-3 text-white">
          <h3 className="line-clamp-2 text-base leading-tight font-semibold drop-shadow">{summary.title}</h3>
          {summary.version && (
            <div className="mt-0.5 flex items-baseline gap-2 text-xs text-white/80">
              <span className="truncate font-medium text-white/95">{summary.version}</span>
            </div>
          )}
        </div>
      </div>

      <div className="flex flex-1 flex-col gap-2.5 p-3">
        <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
          <span title={summary.updatedAt}>{ago(summary.updatedAt)}</span>
          <NumberLine type={type} summary={summary} />
          <PreviousRating type={type} summary={summary} />
          <SignalBadges source={type.sources.find((s) => s.id === summary.source)} signals={summary.signals} />
        </div>

        {summary.searchMatch && <SearchMatchLine match={place ?? summary.searchMatch} className="line-clamp-3" />}
        {/* Judged by what it was found by: not without it */}
        {onJudge && summary.searchMatch && <SearchJudge value={summary.searchFit} onJudge={(fit) => onJudge(summary, fit)} />}

        {/* Of a card whose facets are not read yet ([CardPart]), none yet */}
        <FacetBadges facets={cardFacets(type, summary)} limit={SHOWN_FACET_VALUES} />

        <InterestButtons type={type.id} summary={summary} onMark={(level) => onInterest(summary, level)} className="mt-auto" />
        <RatingButtons
          type={type}
          scale={scale}
          value={summary.grade as Grade | undefined}
          onRate={(grade) => onRate(summary, grade)}
          size="sm"
          disabled={summary.partial === "SITES"}
        />
      </div>
    </article>
  );
  }),
);
