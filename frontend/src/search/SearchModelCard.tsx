import { RefreshCwIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, ensureOk, type ContentTypeInfo, type ModelState } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { SearchQualityDialog } from "./SearchQualityDialog";

/**
 * THE SEARCH AS A MODEL OF THE PAGE OF THE MODELS, as every other (owner, 2026-11-29): learnt of your marks on the
 * snippets shown — when, how long, of how many queries —, how the order learnt ranks the queries it never saw beside the
 * reranker's own, stale when a snippet was marked since; learnt again on asking, its quality query by query in the
 * window of the search's quality.
 */
export function SearchModelCard({
  type,
  m,
  card,
  changed,
}: {
  type: ContentTypeInfo;
  m: ModelState;
  /** The card of a model of the page, given its words and its actions. */
  card: (props: { title: string; hint: string; examples?: string; note?: string; actions: React.ReactNode }) => React.ReactNode;
  changed: () => Promise<unknown>;
}) {
  const { t } = useTranslation("model");
  const fit = async () => {
    ensureOk(await api.POST("/api/types/{type}/models/search/fit", { params: { path: { type: type.id } } }));
    await changed();
  };
  return card({
    title: t("SearchModel.title"),
    hint: t("SearchModel.hint"),
    examples: m.items !== undefined ? t("SearchModel.lines", { count: m.items }) : undefined,
    note: m.baseline ? t("SearchModel.baseline", { value: m.baseline.value.toFixed(2) }) : undefined,
    actions: (
      <>
        <SearchQualityDialog type={type.id} />
        <AsyncButton size="sm" variant="outline" onClick={fit} disabled={m.running} icon={<RefreshCwIcon />} title={t("SearchModel.fitHint")}>
          {t("ModelsScreen.retrain")}
        </AsyncButton>
      </>
    ),
  });
}
