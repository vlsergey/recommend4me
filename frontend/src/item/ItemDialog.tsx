import { lazy, Suspense, useEffect, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { sameItem, type Grade, type ItemSummary, type SearchFit, type SearchMatch } from "@/api/client";
import { ErrorBoundary } from "@/components/ErrorBoundary";
import { Dialog, DialogContent } from "@/components/ui/dialog";
import { useSource } from "@/contenttype/types";
import { useStackedDialog } from "./dialogStack";
import { KEY_GRADES } from "./pieces";
import { WorkOpening } from "./WorkOpening";

// The screen of a work, a part of the code of its own read as the first work is opened (#83): the list is drawn
// without it, the screen's outline standing in its place while it is read
const WorkScreen = lazy(() => import("./WorkScreen").then((m) => ({ default: m.WorkScreen })));

/** The dialog as the whole screen: there is no outside to press. */
const WORK_SCREEN_CLASS = "flex h-dvh w-screen max-w-none flex-col gap-0 overflow-hidden rounded-none p-0 ring-0 sm:w-screen";

type Props = {
  items: ItemSummary[];
  /** Where the line searched for is said in a work, once found: shown in place of its passage. */
  placeOf?: (summary: ItemSummary) => SearchMatch | undefined;
  index: number | null;
  total?: number;
  onIndex: (index: number | null) => void;
  onRate: (summary: ItemSummary, grade: Grade | null) => unknown;
  /** The graded work leaves the list, so the next one takes its place under the same index. */
  ratedLeaves: boolean;
  /** Found by a search: the user's word on whether the work answers the line. */
  onJudge?: (summary: ItemSummary, fit: SearchFit | null) => Promise<unknown>;
  /** The work asked for is being read: the screen opens at once, its parts outlined till it is there ([WorkOpening]). */
  opening?: boolean;
};

/**
 * One work at a time, for going through the list, on a screen of its own ([WorkScreen]): keys 1..5
 * grade and move on, a press on a grade stays, the work's own grade pressed or keyed again is taken back, staying,
 * ←/→ step back and forth without answering, o opens the site, Esc closes. No toast offers to undo here: the press
 * again does (owner, 2026-12-05); [onRate] is one that offers none.
 */
export function ItemDialog({ items, placeOf, index, total, onIndex, onRate, ratedLeaves, onJudge, opening = false }: Props) {
  const { t } = useTranslation("item");
  // The work a press on a grade stays on: most works are marked after their grade, and in the list of
  // the ungraded the grade takes it from the list under the screen
  const [kept, setKept] = useState<ItemSummary | null>(null);
  const listed = index !== null ? items[index] : undefined;
  const summary = kept ?? listed;
  const of = useSource(summary?.source);
  const gone = kept !== null && (listed === undefined || !sameItem(kept, listed));

  useEffect(() => {
    if (!kept && index !== null && index >= items.length) onIndex(items.length > 0 ? items.length - 1 : null);
  }, [kept, index, items.length, onIndex]);

  /** Off the work the screen stayed on: the one that took its place in the list is the next one. */
  const go = (next: number | null) => {
    setKept(null);
    if (next === null || index === null || !gone) return onIndex(next);
    onIndex(items.length === 0 ? null : next > index ? Math.min(index, items.length - 1) : next);
  };

  // The address names the open work, for a link to it, and the keys are this dialog's — while it
  // is on top: a related work's dialog opened over it takes both, and gives them back closed
  const onTop = useStackedDialog(summary ? { source: summary.source, item: summary.item } : null);

  /** A grade by a key: grades and moves on; the work's own grade taken back, staying on it, as its button's. */
  const rate = (grade: Grade) => {
    // A card whose grade is not read yet ([CardPart] SITES) is not graded over it
    if (!summary || index === null || summary.partial === "SITES") return;
    if (summary.grade === grade) return markGrade(null);
    const saved = onRate(summary, grade);
    setKept(null);
    if (!ratedLeaves) onIndex(Math.min(index + 1, items.length - 1));
    return saved;
  };

  /** A grade by a press: the screen stays on the work, the grade shown as the answer gives it. */
  const markGrade = (value: Grade | null) => {
    if (!summary) return;
    setKept(summary);
    return Promise.resolve(onRate(summary, value)).then((updated) => {
      if (updated) setKept(updated as ItemSummary);
      return updated;
    });
  };

  const popup = useRef<HTMLDivElement>(null);

  // Taken before the dialog: its popup stops the arrow keys on their way up
  useEffect(() => {
    if (!summary || index === null) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.ctrlKey || e.metaKey || e.altKey) return;
      if (!onTop()) return;
      const target = e.target as HTMLElement;
      if (target.closest("input, textarea, select, [role=menu], [role=tablist]")) return;
      // A window of its own over the screen — the tags by the text, a sheet — keeps its keys
      const window_ = target.closest("[role=dialog]");
      if (window_ && window_ !== popup.current) return;
      if (e.key === "ArrowRight" || e.key === "j") {
        go(Math.min(index + 1, items.length - 1));
        e.preventDefault();
      } else if (e.key === "ArrowLeft" || e.key === "k") {
        go(Math.max(index - 1, 0));
        e.preventDefault();
      } else if (KEY_GRADES[e.key]) {
        rate(KEY_GRADES[e.key]);
        e.preventDefault();
      } else if (e.key === "o" && summary.url) {
        window.open(summary.url, "_blank", "noreferrer");
      }
    };
    window.addEventListener("keydown", onKey, true);
    return () => window.removeEventListener("keydown", onKey, true);
  });

  return (
    // Esc closes the dialog on top alone, not the one under it too; a work still being read, its screen at once
    <Dialog open={summary !== undefined || opening} onOpenChange={(open) => !open && (summary === undefined || onTop()) && go(null)}>
      <DialogContent ref={popup} className={WORK_SCREEN_CLASS}>
        {!summary && opening && <WorkOpening />}
        {summary && index !== null && of && (
          // A work that fails to draw says so in the dialog, and the next one is drawn anew
          <ErrorBoundary resetKey={`${summary.source}/${summary.item}`} title={t("ItemDialog.failed")}>
            <Suspense fallback={<WorkOpening />}>
            <WorkScreen
              // A new work is a new screen: the editors of the last one do not stay open
              key={`${summary.source}/${summary.item}`}
              type={of.type}
              source={of.source}
              summary={summary}
              index={index}
              count={gone ? items.length + 1 : items.length}
              total={total}
              onIndex={go}
              onRate={markGrade}
              onJudge={onJudge && ((fit) => onJudge(summary, fit))}
              place={placeOf?.(summary)}
            />
            </Suspense>
          </ErrorBoundary>
        )}
      </DialogContent>
    </Dialog>
  );
}
