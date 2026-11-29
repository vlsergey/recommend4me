import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { GaugeIcon, Loader2Icon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, unwrap, type QueryRanks, type SearchQuality, type SearchQualitySum } from "@/api/client";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";

/** The first works of a search counted, as the measure kept counts them: a screen of the list. */
const TOP = 10;

/**
 * "Search quality": every line the user judged snippets for, searched again — in the order learnt of
 * the other lines' marks alone, in the reranker's, and without the reranker — and where the works
 * shown with a snippet judged stand: the first fitting one, the fitting and the not fitting among the
 * first ones; how the closeness by meaning, the corrected and the encoder's own, orders each line's
 * snippets judged; and the weights the order is learnt as, of every line. Measured as the search
 * learns, in the queue of the computations, and kept: read as it was, nothing worked out at the
 * asking; none before the search first learnt.
 */
export function SearchQualityDialog({ type }: { type: string }) {
  const { t } = useTranslation("search");
  const [open, setOpen] = useState(false);
  const quality = useQuery({
    queryKey: ["searchQuality", type],
    enabled: open,
    staleTime: 0,
    queryFn: async () => {
      const result = await api.GET("/api/types/{type}/search/quality", { params: { path: { type } } });
      // Not learnt of any mark yet
      if (result.response.status === 204) return null;
      return unwrap(result);
    },
  });
  const q = quality.data;
  return (
    <>
      <Button variant="ghost" size="icon" title={t("SearchQualityDialog.open")} onClick={() => setOpen(true)}>
        <GaugeIcon />
      </Button>
      <Dialog open={open} onOpenChange={setOpen}>
        <DialogContent className="max-h-[85vh] max-w-3xl overflow-y-auto">
          <DialogHeader>
            <DialogTitle>{t("SearchQualityDialog.title")}</DialogTitle>
            <DialogDescription>{t("SearchQualityDialog.description", { count: TOP })}</DialogDescription>
          </DialogHeader>
          {quality.isFetching && !q && (
            <div className="flex justify-center py-8 text-muted-foreground">
              <Loader2Icon className="size-6 animate-spin" />
            </div>
          )}
          {q === null && <div className="py-6 text-sm text-muted-foreground">{t("SearchQualityDialog.notLearnt")}</div>}
          {q && q.queries.length === 0 && (
            <div className="py-6 text-sm text-muted-foreground">{t("SearchQualityDialog.empty")}</div>
          )}
          {q && q.queries.length > 0 && (
            <div className="flex flex-col gap-4 text-sm">
              <div className="grid grid-cols-[auto_1fr_1fr_1fr] gap-x-4 gap-y-1">
                <span />
                <span className="font-semibold" title={t("SearchQualityDialog.learntHint")}>
                  {t("SearchQualityDialog.learnt")}
                </span>
                <span className="font-semibold">{t("SearchQualityDialog.reranked")}</span>
                <span className="font-semibold">{t("SearchQualityDialog.plain")}</span>
                <Sum label={t("SearchQualityDialog.firstRelevant")} q={q} of={(s) => s.meanReciprocalRank.toFixed(2)} />
                <Sum
                  label={t("SearchQualityDialog.ndcg", { count: TOP })}
                  q={q}
                  of={(s) => (s.meanNdcg === undefined ? "—" : s.meanNdcg.toFixed(2))}
                />
                <Sum
                  label={t("SearchQualityDialog.relevantInTop", { count: TOP })}
                  q={q}
                  of={(s) => t("SearchQualityDialog.ofRelevant", { found: s.relevantInTop, all: s.relevant })}
                />
                <Sum
                  label={t("SearchQualityDialog.partlyInTop", { count: TOP })}
                  q={q}
                  of={(s) => t("SearchQualityDialog.ofRelevant", { found: s.partlyInTop, all: s.partly })}
                />
                <Sum label={t("SearchQualityDialog.irrelevantInTop", { count: TOP })} q={q} of={(s) => String(s.irrelevantInTop)} />
                <Sum label={t("SearchQualityDialog.unjudgedInTop", { count: TOP })} q={q} of={(s) => String(s.unjudgedInTop)} />
                <Sum
                  label={t("SearchQualityDialog.relevantFound")}
                  q={q}
                  of={(s) => t("SearchQualityDialog.ofRelevant", { found: s.relevantFound, all: s.relevant })}
                />
              </div>
              <SnippetOrder learnt={q.snippetsLearnt} plain={q.snippetsPlain} />
              <Weights q={q} />
              <table className="w-full text-xs">
                <thead className="text-muted-foreground">
                  <tr>
                    <th className="py-1 text-left font-normal">{t("SearchQualityDialog.query")}</th>
                    <th className="py-1 text-right font-normal">{t("SearchQualityDialog.judged")}</th>
                    <th className="py-1 text-right font-normal" title={t("SearchQualityDialog.learntHint")}>
                      {t("SearchQualityDialog.learnt")}
                    </th>
                    <th className="py-1 text-right font-normal">{t("SearchQualityDialog.reranked")}</th>
                    <th className="py-1 text-right font-normal">{t("SearchQualityDialog.plain")}</th>
                    <th className="py-1 text-right font-normal" title={t("SearchQualityDialog.snippetsHint")}>
                      {t("SearchQualityDialog.snippets")}
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {q.queries.map((row) => (
                    <tr key={row.query} className="border-t">
                      <td className="py-1">{row.query}</td>
                      <td className="py-1 text-right tabular-nums">
                        {row.relevant}/{row.partly}/{row.irrelevant}
                      </td>
                      <td className="py-1 text-right tabular-nums">
                        <Ranks r={row.learnt} />
                      </td>
                      <td className="py-1 text-right tabular-nums">
                        <Ranks r={row.reranked} />
                      </td>
                      <td className="py-1 text-right tabular-nums">
                        <Ranks r={row.plain} />
                      </td>
                      <td className="py-1 text-right tabular-nums">
                        {share(row.snippetsLearnt)} / {share(row.snippetsPlain)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </DialogContent>
      </Dialog>
    </>
  );
}

/** A share of 0..1 as two digits; a dash of none. */
const share = (x?: number) => (x === undefined ? "—" : x.toFixed(2));

/**
 * How the closeness by meaning orders the snippets judged of every line, the mean of the lines: as
 * corrected by what the other lines taught, and as the encoder has it — what the correction is for.
 */
function SnippetOrder({ learnt, plain }: { learnt?: number; plain?: number }) {
  const { t } = useTranslation("search");
  return (
    <div className="text-xs" title={t("SearchQualityDialog.snippetsHint")}>
      <span className="text-muted-foreground">{t("SearchQualityDialog.snippetOrder")}</span>{" "}
      <span className="tabular-nums">{t("SearchQualityDialog.snippetOrderOf", { learnt: share(learnt), plain: share(plain) })}</span>
    </div>
  );
}

/** A row of the sums: the order learnt, the reranker's, and without the reranker. */
function Sum({ label, q, of }: { label: string; q: SearchQuality; of: (s: SearchQualitySum) => string }) {
  return (
    <>
      <span className="text-muted-foreground">{label}</span>
      <span className="tabular-nums">{of(q.learnt)}</span>
      <span className="tabular-nums">{of(q.reranked)}</span>
      <span className="tabular-nums">{of(q.plain)}</span>
    </>
  );
}

/**
 * What is learnt now, of every line, and when: the correction of the closeness by meaning, and of
 * every feature a work is found by its weight in the order; none while no line has a snippet marked
 * fitting further than another.
 */
function Weights({ q }: { q: SearchQuality }) {
  const { t, i18n } = useTranslation("search");
  const shifted = (
    <div className="text-xs text-muted-foreground">
      {q.shiftedAt
        ? t("SearchQualityDialog.shifted", { at: new Date(q.shiftedAt).toLocaleString(i18n.language) })
        : t("SearchQualityDialog.notShifted")}
    </div>
  );
  if (q.weights.length === 0)
    return (
      <>
        {shifted}
        <div className="text-xs text-muted-foreground">{t("SearchQualityDialog.noWeights")}</div>
      </>
    );
  const at = q.fittedAt ? new Date(q.fittedAt).toLocaleString(i18n.language) : "";
  return (
    <>
      {shifted}
      <div className="flex flex-wrap gap-x-4 gap-y-1 text-xs">
      <span className="text-muted-foreground">{t("SearchQualityDialog.weights", { at })}</span>
      {[...q.weights]
        .sort((a, b) => Math.abs(b.weight) - Math.abs(a.weight))
        .map((w) => (
          <span key={w.feature} className="tabular-nums">
            {t(`SearchQualityDialog.feature.${w.feature}`, { defaultValue: w.feature })} {w.weight >= 0 ? "+" : "−"}
            {Math.abs(w.weight).toFixed(2)}
          </span>
        ))}
      </div>
    </>
  );
}

/** "#3 · ✓4 ≈1 ✗1": where the first fitting work stands, and the judged ones among the first. */
function Ranks({ r }: { r: QueryRanks }) {
  const { t } = useTranslation("search");
  return (
    <span title={t("Ranks.hint", { count: TOP, found: r.relevantFound, unjudged: r.unjudgedInTop })}>
      {r.firstRelevant ? t("Ranks.first", { rank: r.firstRelevant }) : t("Ranks.none")} · ✓{r.relevantInTop}
      {r.partlyInTop > 0 && <> ≈{r.partlyInTop}</>} ✗{r.irrelevantInTop}
    </span>
  );
}
