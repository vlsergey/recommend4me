import { useMutation, useQueryClient } from "@tanstack/react-query";
import { api, unwrap, type ContentTypeInfo, type ItemRef, type ItemSummary } from "@/api/client";
import { toast } from "@/components/ui/toast";
import { findSource } from "@/contenttype/types";
import i18n from "@/i18n/i18n";
import { applyInterest, itemKey } from "./lists";

/** [undo]: a mark given on a card of a list, a toast offering to undo it; on the screen of a work a press again does. */
type Mark = { summary: ItemSummary; interesting: boolean | null; undo: boolean };

async function send(ref: ItemRef, interesting: boolean | null): Promise<ItemSummary> {
  const path = { source: ref.source, item: ref.item };
  return interesting === null
    ? unwrap(await api.DELETE("/api/items/{source}/{item}/interest", { params: { path } }))
    : unwrap(await api.PUT("/api/items/{source}/{item}/interest", { params: { path }, body: { interesting } }));
}

export function interestLabel(interesting: boolean | null | undefined): string {
  return i18n.t(interesting === true ? "MarkInterest.interesting" : interesting === false ? "MarkInterest.dull" : "MarkInterest.cleared", { ns: "item" });
}

/**
 * Marking a work interesting to read or not. Every cached list has the card replaced in place —
 * its order is the model's after the next training. A mark given on a card of a list is told by a toast offering to undo
 * it; on the screen of a work it is taken back by pressing it again (owner, 2026-12-05).
 */
export function useMarkInterest() {
  const queryClient = useQueryClient();

  const apply = (updated: ItemSummary) => {
    applyInterest(queryClient, updated);
    const type = findSource(queryClient.getQueryData<ContentTypeInfo[]>(["types"]), updated.source)?.type;
    queryClient.invalidateQueries({ queryKey: ["model", type?.id] });
    queryClient.invalidateQueries({ queryKey: itemKey(updated) });
    queryClient.invalidateQueries({ queryKey: ["history"] });
  };

  return useMutation({
    mutationFn: ({ summary, interesting }: Mark) => send(summary, interesting),
    onSuccess: (updated, { summary, undo }) => {
      apply(updated);
      if (!undo) return;
      const previous = summary.interest ?? null;
      toast.add({
        title: interestLabel(updated.interest),
        description: `${summary.title} ${summary.version}`.trim(),
        timeout: 5000,
        actionProps: {
          children: i18n.t("MarkInterest.undo", { ns: "item" }),
          // A failure of the undoing told as of any mark, never lost
          onClick: () =>
            send(summary, previous)
              .then(apply)
              .catch((error: Error) =>
                toast.add({ title: i18n.t("MarkInterest.failed", { ns: "item" }), description: error.message, type: "error" }),
              ),
        },
      });
    },
    onError: (error) => toast.add({ title: i18n.t("MarkInterest.failed", { ns: "item" }), description: error.message, type: "error" }),
  });
}
