import { RefreshCwIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, ensureOk, type ContentTypeInfo, type ModelState } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { ModelRow } from "@/model/ModelRow";
import { useModelsChanged } from "@/model/useModel";
import { SearchQualityDialog } from "./SearchQualityDialog";

/**
 * THE SEARCH AS A MODEL OF THE PAGE OF THE MODELS, a row as every other (owner, 2026-11-29): learnt of your marks on the
 * snippets shown — when, how long, of how many queries —, how the order learnt ranks the queries it never saw beside the
 * reranker's own (its mark on the bar), stale when a snippet was marked since; learnt again on asking, its quality query
 * by query in the window of the search's quality.
 */
export function SearchModelRow({ type, m }: { type: ContentTypeInfo; m: ModelState }) {
  const { t } = useTranslation("model");
  const changed = useModelsChanged(type.id, { lists: true });
  const fit = async () => {
    ensureOk(await api.POST("/api/types/{type}/models/search/fit", { params: { path: { type: type.id } } }));
    await changed();
  };
  return (
    <ModelRow
      m={m}
      title={t("SearchModel.title")}
      about={t("SearchModel.hint")}
      learnt={m.items !== undefined ? t("SearchModel.lines", { count: m.items }) : undefined}
      notes={m.baseline ? [t("SearchModel.baseline", { value: m.baseline.value.toFixed(2) })] : []}
      actions={
        <>
          <SearchQualityDialog type={type.id} />
          <AsyncButton size="sm" variant="outline" onClick={fit} disabled={m.running} icon={<RefreshCwIcon />} title={t("SearchModel.fitHint")}>
            {t("ModelsScreen.retrain")}
          </AsyncButton>
        </>
      }
    />
  );
}
