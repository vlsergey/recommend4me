import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Loader2Icon, RotateCcwIcon, ScaleIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, unwrap, type ContentTypeInfo, type MethodQuality, type PairComparison } from "@/api/client";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle, DialogTrigger } from "@/components/ui/dialog";
import { formatDate, percent } from "@/i18n/format";
import { scorerTitle } from "@/i18n/label";
import { cn } from "@/lib/utils";

/** The two searches of pairs a scorer tells the chances of: of the works' duplicates, of the authors'. */
export type PairSearch = "pairs" | "authorPairs";

/** How often a comparison under way is asked for again. */
const POLL_MS = 1500;

/** The comparison of the scorers of the [which] search, last started; none before any. */
async function comparisonOf(type: string, which: PairSearch): Promise<PairComparison | null> {
  const params = { params: { path: { type } } };
  const { data, response } =
    which === "pairs"
      ? await api.GET("/api/types/{type}/models/pairs/comparison", params)
      : await api.GET("/api/types/{type}/models/authorPairs/comparison", params);
  if (response.status === 204) return null;
  return data ?? null;
}

/** The comparison of the scorers of the [which] search, begun or under way. */
async function startOf(type: string, which: PairSearch): Promise<PairComparison> {
  const params = { params: { path: { type } } };
  return unwrap(
    which === "pairs"
      ? await api.POST("/api/types/{type}/models/pairs/comparison", params)
      : await api.POST("/api/types/{type}/models/authorPairs/comparison", params),
  );
}

/**
 * The scorers compared on one search — of the works' duplicates or of the authors' —, in a window of their own: every
 * scorer — the ways the grades and interest are learnt — fitted in the background without a fold of the pairs answered
 * in turn, the fold scored by it, the same folds for every scorer — its line filled in as soon as it is measured.
 * Closing the window does not stop it; the search goes on with its scorer till another is made its own here.
 */
export function PairComparisonDialog({
  type,
  which,
  current,
  onChoose,
  busy,
}: {
  type: ContentTypeInfo;
  which: PairSearch;
  current?: string;
  onChoose: (method: string) => void;
  busy: boolean;
}) {
  const { t } = useTranslation("model");
  const [open, setOpen] = useState(false);
  const queryClient = useQueryClient();
  const key = ["pair-comparison", type.id, which];
  const comparison = useQuery({
    queryKey: key,
    enabled: open,
    queryFn: () => comparisonOf(type.id, which),
    refetchInterval: (q) => (q.state.data && !q.state.data.finishedAt ? POLL_MS : false),
  });
  const start = useMutation({
    mutationFn: () => startOf(type.id, which),
    onSuccess: (data) => queryClient.setQueryData(key, data),
  });
  const c = comparison.data;
  const running = c ? !c.finishedAt : false;

  const opened = (next: boolean) => {
    setOpen(next);
    // Opened with nothing measured yet: measured at once
    if (next && !queryClient.getQueryData(key)) start.mutate();
  };

  return (
    <Dialog open={open} onOpenChange={opened}>
      <DialogTrigger
        render={<Button size="icon-sm" variant="ghost" title={`${t("ScorerComparisonDialog.compare")}: ${t("PairComparisonDialog.compareHint")}`} aria-label={t("ScorerComparisonDialog.compare")} />}
      >
        <ScaleIcon />
      </DialogTrigger>
      <DialogContent className="max-h-[90vh] max-w-3xl overflow-y-auto">
        <DialogHeader>
          <DialogTitle className="flex items-center gap-2">
            <ScaleIcon className="size-5" /> {t(`PairComparisonDialog.title.${which}`)}
          </DialogTitle>
          <DialogDescription>{t(`PairComparisonDialog.description.${which}`)}</DialogDescription>
        </DialogHeader>
        <div className="flex flex-wrap items-center gap-2 text-sm text-muted-foreground">
          {c && (
            <span>
              {c.finishedAt || c.answered > 0 ? t("PairComparisonDialog.answered", { count: c.answered }) : t("ScorerComparisonDialog.reading")}
              {" · "}
              {t("ScorerComparisonDialog.started", { date: formatDate(c.startedAt) })}
              {c.finishedAt && ` · ${t("ScorerComparisonDialog.finished", { date: formatDate(c.finishedAt) })}`}
            </span>
          )}
          <Button size="sm" variant="outline" className="ml-auto" disabled={running || start.isPending} onClick={() => start.mutate()}>
            {running || start.isPending ? <Loader2Icon className="animate-spin" /> : <RotateCcwIcon />}
            {running ? t("ScorerComparisonDialog.computing") : t("ScorerComparisonDialog.recompute")}
          </Button>
        </div>
        {start.isError && <div className="text-sm text-destructive">{t("ScorerComparisonDialog.startFailed", { error: String(start.error.message) })}</div>}
        {c && <Table comparison={c} current={current} onChoose={onChoose} busy={busy} />}
      </DialogContent>
    </Dialog>
  );
}

function Table({ comparison, current, onChoose, busy }: { comparison: PairComparison; current?: string; onChoose: (m: string) => void; busy: boolean }) {
  const { t } = useTranslation("model");
  // A concordance: the most is the best
  const best = Math.max(...comparison.methods.map((m) => m.quality?.value ?? -Infinity));
  return (
    <div className="overflow-hidden rounded-lg border">
      <table className="w-full text-sm">
        <thead className="bg-muted/60 text-xs text-muted-foreground">
          <tr>
            <th className="px-3 py-2 text-left font-medium">{t("PairComparisonDialog.plugin")}</th>
            <th className="px-3 py-2 text-right font-medium" title={t("PairComparisonDialog.concordanceHint")}>
              {t("PairComparisonDialog.concordance")}
            </th>
            <th className="px-3 py-2 text-right font-medium">{t("ScorerComparisonDialog.time")}</th>
            <th className="px-3 py-2" />
          </tr>
        </thead>
        <tbody>
          {comparison.methods.map((q) => (
            <Row key={q.method} q={q} current={q.method === current} best={q.quality?.value === best} onChoose={onChoose} busy={busy} />
          ))}
        </tbody>
      </table>
    </div>
  );
}

function Row({ q, current, best, onChoose, busy }: { q: MethodQuality; current: boolean; best: boolean; onChoose: (m: string) => void; busy: boolean }) {
  const { t } = useTranslation("model");
  return (
    <tr className={cn("border-t", current && "bg-yes/10 font-medium")}>
      <td className="px-3 py-1.5">
        {scorerTitle(q.method)}
        {current && <span className="ml-1 text-xs text-muted-foreground">{t("ScorerComparisonDialog.main")}</span>}
      </td>
      {q.state === "DONE" && q.quality ? (
        <td className={cn("px-3 py-1.5 text-right tabular-nums", best && "font-semibold text-yes")}>
          {percent(q.quality.value)}
          {q.quality.error !== undefined && <span className="text-muted-foreground"> ± {percent(q.quality.error)}</span>}
        </td>
      ) : (
        <td className="px-3 py-1.5 text-right text-muted-foreground">
          {q.state === "WAITING" && t("ScorerComparisonDialog.waiting")}
          {q.state === "MEASURING" && (
            <span className="inline-flex items-center gap-1">
              <Loader2Icon className="size-3 animate-spin" /> {t("ScorerComparisonDialog.measuring")}
            </span>
          )}
          {q.state === "FAILED" && <span className="text-destructive">{t("ScorerComparisonDialog.failed", { error: q.error })}</span>}
          {q.state === "DONE" && t("PairComparisonDialog.nothing")}
        </td>
      )}
      <td className="px-3 py-1.5 text-right tabular-nums text-muted-foreground">
        {q.millis != null ? t("ScorerComparisonDialog.seconds", { value: Math.round(q.millis / 100) / 10 }) : ""}
      </td>
      <td className="px-3 py-1.5 text-right">
        {!current && q.state === "DONE" && q.quality && (
          <Button size="xs" variant="outline" disabled={busy} onClick={() => onChoose(q.method)}>
            {t("ScorerComparisonDialog.makeMain")}
          </Button>
        )}
      </td>
    </tr>
  );
}
