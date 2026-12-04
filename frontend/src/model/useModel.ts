import { useQuery, useQueryClient } from "@tanstack/react-query";
import { api, unwrap, type Grade } from "@/api/client";
import { ITEMS } from "@/item/lists";

/** How often a training the user pressed for is asked about till it ends: a wait for what was asked, not a refresh. */
const PENDING_POLL_MS = 1500;

/**
 * The state of the model of the grades of [type]: read as often as the area showing it chose ([every], docs/ui.md
 * section 5), and while a training the user [pressed] for there runs — never because a grade was given (section 4).
 */
export function useModel(type: string, { every = 0, pressed = false }: { every?: number; pressed?: boolean } = {}) {
  return useQuery({
    queryKey: ["model", type],
    queryFn: async () => unwrap(await api.GET("/api/types/{type}/model", { params: { path: { type } } })),
    refetchInterval: (q) => every || (pressed && q.state.data?.training ? PENDING_POLL_MS : false),
  });
}

/**
 * Whether the model of the grades of [type] is trained but not measured on works it had not seen — of too few grades
 * for its folds (#61): its numbers a guess, shown so.
 */
export function useUnmeasured(type: string): boolean {
  const model = useModel(type).data;
  return !!model?.trained && !model.metrics;
}

/** Where every grade fell on the user's 0..10, as the trained model has it; empty before training. */
export function useLadder(type: string): Partial<Record<Grade, number>> {
  const ladder = useModel(type).data?.ladder ?? [];
  return Object.fromEntries(ladder.map((l) => [l.grade, l.score]));
}

/** The key of the models of [type] as the page of the models reads them. */
export const modelsKey = (type: string) => ["models", type];

/** Every model of [type], how it was last fitted: read as often as the page chose ([every], docs/ui.md section 5). */
export function useModels(type: string, every: number) {
  return useQuery({
    queryKey: modelsKey(type),
    queryFn: async () => unwrap(await api.GET("/api/types/{type}/models", { params: { path: { type } } })),
    refetchInterval: every || false,
  });
}

/**
 * The models of [type] asked for again — and, of [lists], the model of the grades and the lists its scores sort —: after
 * a model is fitted or its method chosen.
 */
export function useModelsChanged(type: string, { lists = false }: { lists?: boolean } = {}) {
  const queryClient = useQueryClient();
  return () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: modelsKey(type) }),
      lists && queryClient.invalidateQueries({ queryKey: ["model", type] }),
      lists && queryClient.invalidateQueries({ queryKey: [ITEMS, type] }),
    ]);
}
