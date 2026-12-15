import createClient from "openapi-fetch";
import i18n, { currentLocale } from "@/i18n/i18n";
import { label } from "@/i18n/label";
import type { components, paths } from "./schema";

export const api = createClient<paths>({ baseUrl: "" });

// Every request asks for the language of the interface: the server words nothing itself, but what
// it asks of others — a catalogue's names of the universes — comes in it
api.use({
  onRequest({ request }) {
    request.headers.set("Accept-Language", currentLocale());
    return request;
  },
});

type Schemas = components["schemas"];
export type Problem = Schemas["Problem"];
export type ContentTypeInfo = Schemas["ContentTypeInfo"];
export type SourceInfo = Schemas["SourceInfo"];
export type SourceMode = Schemas["SourceMode"];
export type CapturedPageInfo = Schemas["CapturedPageInfo"];
export type TagsByText = Schemas["TagsByText"];
export type TagByText = Schemas["TagByText"];
export type TagByTextVerdict = Schemas["TagByTextAnswer"]["verdict"];
export type AnsweredFacet = Schemas["AnsweredFacet"];
export type MarkedWork = Schemas["MarkedWork"];
export type MarkingRow = Schemas["MarkingRow"];
export type MarkVerdict = Schemas["MarkVerdict"];
export type MarkingOrder = Schemas["MarkingOrder"];
export type Pairing = Schemas["Pairing"];
export type DuplicatePage = Schemas["DuplicatePage"];
export type MarkedWorks = Schemas["MarkedWorks"];
export type AuthorPage = Schemas["AuthorPage"];
export type AuthorOfferPage = Schemas["AuthorOfferPage"];
export type SeriesPage = Schemas["SeriesPage"];
export type DuplicatePair = Schemas["DuplicatePair"];
export type AuthorKind = Schemas["AuthorKind"];
export type AuthorOffer = Schemas["AuthorOffer"];
export type AuthorOfferRow = Schemas["AuthorOfferRow"];
export type AuthorSaid = Schemas["AuthorSaid"];
export type AuthorSide = Schemas["AuthorSide"];
export type AuthorMergedBy = Schemas["AuthorMergedBy"];
export type AuthorWork = Schemas["AuthorWork"];
export type FoundAuthorEntry = Schemas["FoundAuthorEntry"];
export type DuplicateWork = Schemas["DuplicateWork"];
export type PairRow = Schemas["PairRow"];
export type PairCell = Schemas["PairCell"];
export type PairMeasure = Schemas["PairMeasure"];
export type AuthorKin = Schemas["AuthorKin"];
export type SizeNumber = Schemas["SizeNumber"];
export type DuplicateSort = Schemas["DuplicateSort"];
export type WorkPairJournalPage = Schemas["WorkPairJournalPage"];
export type WorkPairJournalEntry = Schemas["WorkPairJournalEntry"];
export type NumberInfo = Schemas["NumberInfo"];
export type ItemView = Schemas["ItemView"];
export type ItemSort = Schemas["ItemSort"];
export type ItemFacet = Schemas["ItemFacet"];
export type FacetValueInfo = Schemas["FacetValueInfo"];
export type CharacterMark = Schemas["CharacterMark"];
export type ItemSummary = Schemas["ItemSummary"];
export type ItemDetails = Schemas["ItemDetails"];
export type ItemPrediction = Schemas["ItemPrediction"];
export type ItemPage = Schemas["ItemPage"];
export type ItemRefs = Schemas["ItemRefs"];
export type CardFacets = Schemas["CardFacets"];
export type ItemQuery = Schemas["ItemQuery"];
export type PageRefinement = Schemas["PageRefinement"];
export type CardPart = Schemas["CardPart"];
export type ItemRef = Schemas["ItemRef"];
export type WorkSite = Schemas["WorkSite"];
export type SiteSaid = Schemas["SiteSaid"];
export type SiteWord = Schemas["SiteWord"];
export type WorkRelation = Schemas["WorkRelation"];
export type HistoryEntry = Schemas["HistoryEntry"];
export type SearchMatch = Schemas["SearchMatch"];
export type QueryRanks = Schemas["QueryRanks"];
export type SearchFit = Schemas["SearchFit"];
export type SearchQuality = Schemas["SearchQuality"];
export type SearchQualitySum = Schemas["SearchQualitySum"];
export type FacetFilter = Schemas["FacetFilter"];
export type FilterValue = Schemas["FilterValue"];
export type TextValue = Schemas["TextValue"];
export type NumberValue = Schemas["NumberValue"];
export type PartInfo = Schemas["PartInfo"];
export type PictureInfo = Schemas["PictureInfo"];
export type PictureMatch = Schemas["PictureMatch"];
export type ReviewInfo = Schemas["ReviewInfo"];
export type ReviewMatch = Schemas["ReviewMatch"];
export type FeatureContribution = Schemas["FeatureContribution"];
export type ContributionGroup = Schemas["ContributionGroup"];
export type HeldOut = Schemas["HeldOut"];
export type RelatedWorks = Schemas["RelatedWorks"];
export type SeriesDetails = Schemas["SeriesDetails"];
export type SeriesSite = Schemas["SeriesSite"];
export type FacetRole = Schemas["FacetRole"];
export type NumberRole = Schemas["NumberRole"];
export type Grade = Schemas["Grade"];
export type JobStatus = Schemas["JobStatus"];
export type ModelInfo = Schemas["ModelInfo"];
export type ModelCandidate = Schemas["ModelCandidate"];
export type ScorerQuality = Schemas["ScorerQuality"];
export type ScorerComparison = Schemas["ScorerComparison"];
export type FandomWayComparison = Schemas["FandomWayComparison"];
export type GradeOnScale = Schemas["GradeOnScale"];
export type SourceSettings = Schemas["SourceSettings"];
export type SettingValue = Schemas["SettingValue"];
export type WorkStatus = Schemas["WorkStatus"];
export type RatingRecord = Schemas["RatingRecord"];
export type SignalInfo = Schemas["SignalInfo"];
export type CatalogueProgress = Schemas["CatalogueProgress"];
export type FacetSuggestions = Schemas["FacetSuggestions"];
export type SuggestedValue = Schemas["SuggestedValue"];
export type Candidate = Schemas["Candidate"];
export type MentionQuote = Schemas["MentionQuote"];
export type CatalogueEntryRef = Schemas["CatalogueEntryRef"];
export type UniverseInfo = Schemas["UniverseInfo"];
export type UniverseEntryInfo = Schemas["UniverseEntryInfo"];
export type UniverseEntryRemoval = Schemas["UniverseEntryRemoval"];
export type UniverseSite = Schemas["UniverseSite"];
export type UniverseRelation = Schemas["UniverseRelation"];
export type SimilarUniverse = Schemas["SimilarUniverse"];
export type FoundUniverse = Schemas["FoundUniverse"];
export type CharacterInfo = Schemas["CharacterInfo"];
export type CharacterRef = Schemas["CharacterRef"];
export type CharacterMergePreview = Schemas["CharacterMergePreview"];
export type UniverseClassInfo = Schemas["UniverseClassInfo"];
export type TagInfo = Schemas["TagInfo"];
export type TagPage = Schemas["TagPage"];
export type TagNameRule = Schemas["TagNameRule"];
export type SimilarTag = Schemas["SimilarTag"];
export type SimilarTagPage = Schemas["SimilarTagPage"];
export type TagRelation = Schemas["TagRelation"];
export type TagRef = Schemas["TagRef"];
export type FacetValueUse = Schemas["FacetValueUse"];
export type TagGroup = Schemas["TagGroup"];
export type TagGroupKey = Schemas["TagGroupKey"];
export type TagUniverse = Schemas["TagUniverse"];
export type TagVariantInfo = Schemas["TagVariantInfo"];
export type FoundTagEntry = Schemas["FoundTagEntry"];
export type HierarchyOffer = Schemas["HierarchyOffer"];
export type HierarchyOffers = Schemas["HierarchyOffers"];
export type ModelState = Schemas["ModelState"];
export type ModelTrial = Schemas["ModelTrial"];
export type QueuedTask = Schemas["QueuedTask"];
export type Queue = Schemas["TaskQueue"];
export type TaskRow = Schemas["TaskRow"];
export type TaskPlanned = Schemas["TaskPlanned"];
export type FacetComparison = Schemas["FacetComparison"];
export type PairComparison = Schemas["PairComparison"];
export type MethodQuality = Schemas["MethodQuality"];

/**
 * The failure of a call as the user should read it. The backend answers an error as
 * application/problem+json ([Problem]) and words nothing for the user: what went wrong is the key
 * of its words (`code`, "standard:error.noField") with the values they are filled with (`params`) —
 * a value that is itself a key, the label of a field, given in its words. A problem without a code
 * says what went wrong in its `detail`, for the log; without that either, the HTTP status.
 */
export function failure(result: { error?: unknown; response: Response }): Error {
  const problem = (typeof result.error === "object" && result.error !== null ? result.error : {}) as Problem;
  if (typeof problem.code === "string" && problem.code !== "") {
    const params = Object.fromEntries(Object.entries(problem.params ?? {}).map(([name, value]) => [name, isKey(value) ? label(value) : value]));
    return new Error(label(problem.code, params));
  }
  const detail = problem.detail;
  return new Error(typeof detail === "string" && detail !== "" ? detail : `HTTP ${result.response.status}`);
}

/** A value of a problem's params that is a key of words: "<namespace>:<key>" of a namespace the interface has. */
function isKey(value: string): boolean {
  return /^[\w.-]+:[^\s:]+$/.test(value) && i18n.exists(value);
}

/** Returns the body of a successful response or throws with the reason the backend gave. */
export function unwrap<T>(result: { data?: T; error?: unknown; response: Response }): T {
  if (result.data === undefined) throw failure(result);
  return result.data;
}

/**
 * Throws with the reason the backend gave unless the response is a success: for the calls that
 * return nothing, which openapi-fetch reports as an `error` field rather than by throwing.
 */
export function ensureOk(result: { error?: unknown; response: Response }): void {
  if (!result.response.ok) throw failure(result);
}

/** The key of an item across sources: one card, one cache entry. */
export function refKey(ref: { source: string; item: number }): string {
  return `${ref.source}/${ref.item}`;
}

export function sameItem(a: { source: string; item: number }, b: { source: string; item: number }): boolean {
  return a.source === b.source && a.item === b.item;
}

/**
 * A picture of the item: 0 the cover, 1.. the screenshots. The preview is kept locally; the
 * original may not be — the backend then sends the browser to the site for it.
 */
export function pictureSrc(ref: { source: string; item: number }, position: number, full = false): string {
  return `/api/items/${encodeURIComponent(ref.source)}/${ref.item}/pictures/${position}${full ? "?full=true" : ""}`;
}
