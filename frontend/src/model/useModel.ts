import { useMemo } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { api, unwrap, type Grade, type ModelInfo, type ModelState } from "@/api/client";
import type { Reading } from "@/components/Refreshable";
import { ITEMS } from "@/item/lists";

/** The reading of the state of the model of the grades of [type]. */
export const modelReading = (type: string): Reading<ModelInfo> => ({
  queryKey: ["model", type],
  queryFn: async () => unwrap(await api.GET("/api/types/{type}/model", { params: { path: { type } } })),
});

/**
 * The state of the model of the grades of [type], read once by what shows many works; the page of the models reads it
 * as often as its area ([GradeRow][./GradeModel]) — never because a grade was given (docs/ui.md, section 4).
 */
export function useModel(type: string) {
  return useQuery(modelReading(type));
}

/** The scale the model of the grades shows its predictions on. */
export type ModelScale = {
  /** Where every grade fell on the user's 0..10, as the trained model has it; empty before training. */
  ladder: Partial<Record<Grade, number>>;
  /** Trained but not measured on works it had not seen — of too few grades for its folds (#61): its numbers a guess. */
  unmeasured: boolean;
};

/**
 * The scale of the model of the grades of [type]: read once by what shows many works — the list, a work's screen — and
 * handed to each (#80), the same object while the model is the same, so a card drawn of it is not drawn again.
 */
export function useModelScale(type: string): ModelScale {
  const model = useModel(type).data;
  const ladder = model?.ladder;
  const unmeasured = !!model?.trained && !model.metrics;
  return useMemo(() => ({ ladder: Object.fromEntries((ladder ?? []).map((l) => [l.grade, l.score])), unmeasured }), [ladder, unmeasured]);
}

/** The key of the models of [type] as the page of the models reads them. */
export const modelsKey = (type: string) => ["models", type];

/** The reading of every model of [type], how it was last fitted. */
export const modelsReading = (type: string): Reading<ModelState[]> => ({
  queryKey: modelsKey(type),
  queryFn: async () => unwrap(await api.GET("/api/types/{type}/models", { params: { path: { type } } })),
});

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
