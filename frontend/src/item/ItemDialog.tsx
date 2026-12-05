import { lazy, Suspense, useEffect, useRef } from "react";
import { useTranslation } from "react-i18next";
import type { Grade, ItemSummary, SearchFit } from "@/api/client";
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
  index: number | null;
  total: number;
  onIndex: (index: number | null) => void;
  onRate: (summary: ItemSummary, grade: Grade | null) => unknown;
  /** Found by a search: the user's word on whether the work answers the line. */
  onJudge?: (summary: ItemSummary, fit: SearchFit | null) => Promise<unknown>;
  /** The work asked for is being read: the screen opens at once, its parts outlined till it is there ([WorkOpening]). */
  opening?: boolean;
};

/**
 * One work at a time, for going through the list, on a screen of its own ([WorkScreen]): keys 1..5
 * grade and move on — the work's own grade again taken back, staying —, a press on a grade stays, ←/→ step back and
 * forth without answering, o opens the site, Esc closes. A graded work stays in the list where it stood (`applyGrade`).
 */
export function ItemDialog({ items, index, total, onIndex, onRate, onJudge, opening = false }: Props) {
  const { t } = useTranslation("item");
  const summary = index !== null ? items[index] : undefined;
  const of = useSource(summary?.source);

  // A list read again shorter than where the screen stood: its last work
  useEffect(() => {
    if (index !== null && index >= items.length) onIndex(items.length > 0 ? items.length - 1 : null);
  }, [index, items.length, onIndex]);

  // The address names the open work, for a link to it, and the keys are this dialog's — while it
  // is on top: a related work's dialog opened over it takes both, and gives them back closed
  const onTop = useStackedDialog(summary ? { source: summary.source, item: summary.item } : null);

  /** A grade by a key: grades and moves on; the work's own grade taken back, staying on it, as its button's. */
  const rate = (grade: Grade) => {
    // A card whose grade is not read yet ([CardPart] SITES) is not graded over it
    if (!summary || index === null || summary.partial === "SITES") return;
    const again = summary.grade === grade;
    const saved = onRate(summary, again ? null : grade);
    if (!again) onIndex(Math.min(index + 1, items.length - 1));
    return saved;
  };

  /** A grade by a press: the screen stays on the work, the grade shown as the list has it once kept. */
  const grade = (value: Grade | null) => (summary ? onRate(summary, value) : undefined);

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
        onIndex(Math.min(index + 1, items.length - 1));
        e.preventDefault();
      } else if (e.key === "ArrowLeft" || e.key === "k") {
        onIndex(Math.max(index - 1, 0));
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
    <Dialog open={summary !== undefined || opening} onOpenChange={(open) => !open && (summary === undefined || onTop()) && onIndex(null)}>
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
              count={items.length}
              total={total}
              onIndex={onIndex}
              onRate={grade}
              onJudge={onJudge && ((fit) => onJudge(summary, fit))}
            />
            </Suspense>
          </ErrorBoundary>
        )}
      </DialogContent>
    </Dialog>
  );
}
