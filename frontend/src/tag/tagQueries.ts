import { useQueryClient } from "@tanstack/react-query";
import type { TagInfo, TagPage } from "@/api/client";

/** The cache key of everything of the tags, of every type: ["tags", …]. */
export const TAGS = "tags";

/** The quiet after the last change of the tags after which they are read anew (docs/ui.md, section 4). */
const SETTLE_MS = 2000;

/** The reading anew waiting for the quiet, one for every screen: a new change moves it on. */
let quiet: ReturnType<typeof setTimeout> | undefined;
/** Whether the reading waiting reads the works too: a change made off a work's own screen asked for it. */
let worksToo = false;

/**
 * What a change of the tags is shown and read anew by. The tag as the application kept it ([kept]) is shown at once,
 * on its screen and in the lists of the tags; the tags, the works and the filters are read anew in the background
 * 2 s after the last change — a dictionary, whose order a merge changes (docs/ui.md, section 4) — never waited for
 * by the button pressed. The works not when the change was made on a work's own screen ([works] false), which shows
 * it at once and reads the work anew once its answers are quiet.
 */
export function useTagsChanged() {
  const queryClient = useQueryClient();
  return (kept?: TagInfo, { works = true }: { works?: boolean } = {}) => {
    if (kept) {
      queryClient.setQueryData<TagInfo>([TAGS, "one", kept.key], (was) => was && kept);
      queryClient.setQueriesData<TagPage>({ queryKey: [TAGS, "list"] }, (page) => page && { ...page, tags: page.tags.map((t) => (t.key === kept.key ? kept : t)) });
    }
    worksToo ||= works;
    clearTimeout(quiet);
    quiet = setTimeout(() => {
      queryClient.invalidateQueries({ queryKey: [TAGS] });
      if (worksToo) queryClient.invalidateQueries({ queryKey: ["item"] });
      queryClient.invalidateQueries({ queryKey: ["facets"] });
      worksToo = false;
    }, SETTLE_MS);
  };
}
