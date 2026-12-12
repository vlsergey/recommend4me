import { useQuery } from "@tanstack/react-query";
import { api, unwrap, type ItemRef, type SourceInfo, type TagGroupKey } from "@/api/client";

export function suggestionsKey(ref: ItemRef) {
  return ["suggestions", ref.source, ref.item];
}

/**
 * The values the application suggests for the item's facets — ones the work lacks and more likely
 * has than not; asked for only when the source has a facet to suggest values of.
 */
export function useSuggestions(ref: ItemRef, source: SourceInfo | undefined) {
  return useQuery({
    queryKey: suggestionsKey(ref),
    enabled: source?.facets.some((f) => f.suggest) ?? false,
    queryFn: async () =>
      unwrap(await api.GET("/api/items/{source}/{item}/suggestions", { params: { path: { source: ref.source, item: ref.item } } })),
  });
}

/**
 * The candidates of one facet of the item — every one, or the likeliest [limit] and the [named] most
 * named by its texts besides; of the tags, those of a [group] alone. The prefix of them all is the
 * item's, of a facet the facet's, of a group of its tags the group's.
 */
export function candidatesKey(ref: ItemRef, facet?: string, limit?: number, named?: number, group?: TagGroupKey) {
  return facet === undefined ? ["candidates", ref.source, ref.item] : ["candidates", ref.source, ref.item, facet, group ?? "", limit ?? "all", named ?? 0];
}

/** How long candidates just read stay current: an answer reads them anew all the same (invalidated). */
const JUST_READ = 5_000;

/**
 * The query of the candidates of a facet of the work: every one, or the likeliest [limit] alone and the [named] most
 * named besides; of the tags, those of a [group] alone — "…" of a group reads its own.
 */
export function candidatesQuery(ref: ItemRef, facet: string, limit?: number, named?: number, group?: TagGroupKey) {
  return {
    queryKey: candidatesKey(ref, facet, limit, named, group),
    // Read by the press of "…" just before the line shows them: not read again at once as it does
    staleTime: limit === undefined ? 0 : JUST_READ,
    queryFn: async () =>
      unwrap(
        await api.GET("/api/items/{source}/{item}/candidates", {
          params: { path: { source: ref.source, item: ref.item }, query: { facet, limit, named, group } },
        }),
      ),
  };
}

/**
 * What the candidates of so many asked for show while more are read — a value of the line answered
 * on, the line longer —: the ones shown stay till the next come; never those of another work, facet
 * or group, whose chips would answer on this one.
 */
export function shownWhileRead(ref: ItemRef, facet: string, limit?: number, group?: TagGroupKey) {
  const own = candidatesKey(ref, facet, undefined, undefined, group).slice(0, -2);
  return <T>(previous: T | undefined, query?: { queryKey: readonly unknown[] }) =>
    limit !== undefined && query && own.every((part, i) => query.queryKey[i] === part) ? previous : undefined;
}

/**
 * Every value of a facet the work may be given and lacks — the characters of its universes, the
 * pairs of its characters — with the model's chance and how often its texts name it, the likeliest
 * first, or the likeliest [limit] alone and the [named] most named besides: of the tags, every one is
 * thousands; asked for only when [enabled].
 */
export function useCandidates(ref: ItemRef, facet: string, enabled: boolean, limit?: number, named?: number) {
  return useQuery({
    ...candidatesQuery(ref, facet, limit, named),
    enabled,
    placeholderData: shownWhileRead(ref, facet, limit),
  });
}
