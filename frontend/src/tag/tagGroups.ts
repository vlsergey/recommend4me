import { useQuery } from "@tanstack/react-query";
import { api, unwrap, type TagGroup, type TagGroupKey } from "@/api/client";
import { TAGS } from "./tagQueries";

/** The group a tag of no group told is shown in: every tag is in one, "misc" till it is sorted. */
export const UNSORTED: TagGroupKey = "misc";

/**
 * THE GROUPS OF THE TAGS (docs/tagging.md, section 2): one list for the whole application, in the order a work's tags
 * are shown, those of a spoiler group hidden on a work not graded. Named by the words of the interface, by the key.
 */
export function useTagGroups(enabled = true) {
  return useQuery({
    queryKey: [TAGS, "groups"],
    enabled,
    queryFn: async () => unwrap(await api.GET("/api/tags/groups")).sort((a, b) => a.position - b.position),
  });
}

/** The group of a value, a candidate or a statement of the tags: its own, "misc" of none told. */
export const groupOf = (v: { group?: TagGroupKey | null }): TagGroupKey => v.group ?? UNSORTED;

/** The keys of the spoiler groups among [groups]. */
export const spoilerGroups = (groups: TagGroup[]): ReadonlySet<TagGroupKey> => new Set(groups.filter((g) => g.spoiler).map((g) => g.key));
