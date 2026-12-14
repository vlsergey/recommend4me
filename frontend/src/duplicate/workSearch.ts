import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { api, type ItemPage, type ItemRef, unwrap } from "@/api/client";
import { readVersions } from "@/item/pageVersions";

/** A line pasted from a site's address bar: the items at that address, not a search by words. */
const isAddress = (line: string) => /^https?:\/\//.test(line);

/**
 * THE WORKS A LINE FINDS, to compare with a work by hand: words searched as the list searches them (listItems — by
 * words and by meaning, then reranked), every work of the type, graded or not, each version of the search given as it
 * comes; or the address of a page pasted from a site, the items there. [limit] works at most, [none] left out.
 */
export function useWorkSearch(type: string, line: string, limit: number, none: (found: ItemRef) => boolean) {
  const address = isAddress(line);
  const byAddress = useQuery({
    queryKey: ["link-lookup", type, line],
    enabled: address,
    queryFn: async () => unwrap(await api.GET("/api/types/{type}/lookup", { params: { path: { type }, query: { address: line } } })),
  });
  // The early versions of the search of [line], shown till its last comes
  const [early, setEarly] = useState<{ line: string; page: ItemPage }>();
  const byWords = useQuery({
    queryKey: ["work-search", type, line],
    enabled: line !== "" && !address,
    // A line searched for is stemmed as the language of the interface: read again in another (#84)
    meta: { worded: true },
    queryFn: async ({ signal }) => (await readVersions(type, { view: "ALL", search: line, offset: 0, limit }, signal, (page) => setEarly({ line, page }))) ?? null,
  });
  const page = byWords.data ?? (early?.line === line ? early.page : undefined);
  const items: ItemRef[] | undefined = address ? byAddress.data : line === "" ? undefined : page?.items;
  const found = items?.filter((s) => !none(s)).map((s) => ({ source: s.source, item: s.item }));
  const query = address ? byAddress : byWords;
  return { found, searching: query.isFetching, done: query.isSuccess && !query.isFetching };
}
