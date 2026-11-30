import { useQuery } from "@tanstack/react-query";
import { api, unwrap, type Grade } from "@/api/client";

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

/** Where every grade fell on the user's 0..10, as the trained model has it; empty before training. */
export function useLadder(type: string): Partial<Record<Grade, number>> {
  const ladder = useModel(type).data?.ladder ?? [];
  return Object.fromEntries(ladder.map((l) => [l.grade, l.score]));
}
