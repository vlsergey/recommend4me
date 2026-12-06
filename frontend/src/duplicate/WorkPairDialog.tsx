import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { api, ensureOk, unwrap, type ContentTypeInfo, type ItemRef } from "@/api/client";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { ITEMS, itemKey } from "@/item/lists";
import { PairAnswers } from "./PairAnswers";
import { PairFacts, PairGrid } from "./PairCompare";
import type { Verdict } from "./verdicts";

/**
 * TWO WORKS COMPARED IN A WINDOW OF THEIR OWN, opened from where a pair of them is named without its fields — the pairs
 * of works of two authors (owner, 2026-12-06: "pressing the percentage of the works' likeness opens the dialog of the
 * comparison of the works"): the pair as the screen of duplicates shows it ([PairFacts], [PairGrid]) — how alike they
 * are, as the last search kept them or worked out now — and the same words on it ([PairAnswers]). A word kept, the pair
 * is read again and shown with it; the lists the pair's works are in read when shown next, [onAnswered] told.
 */
export function WorkPairDialog({
  type,
  first,
  second,
  onClose,
  onAnswered,
}: {
  type: ContentTypeInfo;
  first: ItemRef;
  second: ItemRef;
  onClose: () => void;
  onAnswered: () => void;
}) {
  const { t } = useTranslation("duplicate");
  const queryClient = useQueryClient();
  const asked = { source: first.source, item: first.item, otherSource: second.source, otherItem: second.item };
  const pair = useQuery({
    queryKey: ["duplicates", type.id, "pair", first.source, first.item, second.source, second.item],
    queryFn: async () => unwrap(await api.GET("/api/types/{type}/duplicates/pair", { params: { path: { type: type.id }, query: asked } })),
  });
  /** The word kept: the pair read again to show it, what else shows the two works marked out of date. */
  const kept = async () => {
    await pair.refetch();
    queryClient.invalidateQueries({ queryKey: ["duplicates", type.id], refetchType: "none" });
    queryClient.invalidateQueries({ queryKey: itemKey(first), refetchType: "none" });
    queryClient.invalidateQueries({ queryKey: itemKey(second), refetchType: "none" });
    queryClient.invalidateQueries({ queryKey: [ITEMS], refetchType: "none" });
    onAnswered();
  };
  const answer = async (verdict: Verdict) => {
    ensureOk(await api.PUT("/api/types/{type}/duplicates/answer", { params: { path: { type: type.id } }, body: { first, second, verdict } }));
    await kept();
  };
  const unanswer = async () => {
    ensureOk(await api.DELETE("/api/types/{type}/duplicates/answer", { params: { path: { type: type.id }, query: asked } }));
    await kept();
  };
  const p = pair.data;
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-4xl">
        <DialogHeader>
          <DialogTitle>{t("WorkPairDialog.title")}</DialogTitle>
          <DialogDescription>{t("WorkPairDialog.description")}</DialogDescription>
        </DialogHeader>
        {pair.isLoading && <p className="text-sm text-muted-foreground">{t("WorkPairDialog.loading")}</p>}
        {pair.isError && <p className="text-sm text-destructive">{t("WorkPairDialog.failed", { error: pair.error.message })}</p>}
        {p && (
          <div className="flex min-w-0 flex-col gap-3">
            <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
              <PairFacts pair={p} />
              <PairAnswers pair={p} locked={pair.isFetching} answer={answer} unanswer={unanswer} />
            </div>
            <PairGrid pair={p} />
          </div>
        )}
      </DialogContent>
    </Dialog>
  );
}
