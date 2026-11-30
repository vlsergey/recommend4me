import type { ContentTypeInfo, ItemFacet, ItemSummary } from "@/api/client";

/**
 * The facets a work's card shows, in the list's grid and in its rows: a facet of the site is left out once every facet
 * of the application's layer that reads it (`FacetInfo.originalFacet`: the site's fandoms read by the kind and the
 * universe) has a value of the work's own — the site's word is then said by the work's normalized values. One still
 * without its value keeps the site's word shown: a work told a fan fiction of no universe yet keeps its fandoms.
 */
export function cardFacets(type: ContentTypeInfo, summary: ItemSummary): ItemFacet[] {
  const facets = summary.facets ?? [];
  const layer = type.sources.find((s) => s.id === summary.source)?.facets.filter((f) => f.editable) ?? [];
  // A value of the work's own: neither only offered to answer on nor taken away by the user
  const valued = (key: string) => facets.some((f) => f.facet === key && f.values.some((v) => !v.offered && v.corrected !== "REMOVED"));
  const saidByLayer = (site: string) => {
    const readers = layer.filter((f) => f.originalFacet === site);
    return readers.length > 0 && readers.every((f) => valued(f.key));
  };
  return facets.filter((f) => f.editable || !saidByLayer(f.facet));
}
