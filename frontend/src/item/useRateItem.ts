import { useMutation, useQueryClient } from "@tanstack/react-query";
import { api, unwrap, type ContentTypeInfo, type Grade, type ItemRef, type ItemSummary, type RatingRecord } from "@/api/client";
import { toast } from "@/components/ui/toast";
import { findSource } from "@/contenttype/types";
import i18n from "@/i18n/i18n";
import { applyGrade, itemKey } from "./lists";
import { heldOutLater } from "./useHeldOut";
import { readWork } from "./workRead";

type Rate = { summary: ItemSummary; grade: Grade | null };

async function send(ref: ItemRef, grade: Grade | null): Promise<ItemSummary> {
  const path = { source: ref.source, item: ref.item };
  return grade === null
    ? unwrap(await api.DELETE("/api/items/{source}/{item}/rating", { params: { path } }))
    : unwrap(await api.PUT("/api/items/{source}/{item}/rating", { params: { path }, body: { grade } }));
}

/**
 * Grading an item. Every cached list has the card updated in place, where it stands — in the "unrated" view too,
 * till the list is read again: a grade is taken back by pressing it again, as in the extension (owner, 2026-12-05).
 */
export function useRateItem() {
  const queryClient = useQueryClient();

  const apply = (updated: ItemSummary) => {
    applyGrade(queryClient, updated);
    const type = findSource(queryClient.getQueryData<ContentTypeInfo[]>(["types"]), updated.source)?.type;
    queryClient.invalidateQueries({ queryKey: ["model", type?.id] });
    queryClient.invalidateQueries({ queryKey: itemKey(updated) });
    queryClient.invalidateQueries({ queryKey: ["history"] });
    heldOutLater(queryClient, updated);
  };

  return useMutation({
    mutationFn: ({ summary, grade }: Rate) => send(summary, grade),
    onSuccess: apply,
    onError: (error) => toast.add({ title: i18n.t("RateItem.failed", { ns: "item" }), description: error.message, type: "error" }),
  });
}

/**
 * Takes back one grade of the work's history: of an earlier version, or of another item of the
 * work. The shown item is read anew — its card's grade may come from the grade taken back — and
 * its card is updated in the lists as a new grade of it would be.
 */
export function useTakeBackGrade(shown: ItemRef) {
  const queryClient = useQueryClient();
  return async (record: RatingRecord) => {
    unwrap(
      await api.DELETE("/api/items/{source}/{item}/rating", {
        params: { path: { source: record.source, item: record.item }, query: { version: record.version || undefined } },
      }),
    );
    const details = await readWork(queryClient, shown);
    queryClient.setQueryData(itemKey(shown), details);
    applyGrade(queryClient, details.summary);
    heldOutLater(queryClient, details.summary);
    const type = findSource(queryClient.getQueryData<ContentTypeInfo[]>(["types"]), shown.source)?.type;
    queryClient.invalidateQueries({ queryKey: ["model", type?.id] });
    queryClient.invalidateQueries({ queryKey: ["history"] });
  };
}
