import { useMutation } from "@tanstack/react-query";
import { RefreshCwIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, ensureOk, unwrap, type ContentTypeInfo, type ModelState } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { scorerTitle } from "@/i18n/label";
import { MethodChoice, ModelRow } from "./ModelRow";
import { ScorerComparisonDialog } from "./ScorerComparisonDialog";
import { useModelsChanged } from "./useModel";

/**
 * THE MODEL OF INTEREST AS A ROW of the page of the models: learnt of the marks of interest, its scorer its own, apart
 * from the grades', chosen and compared; fitted again on asking.
 */
export function InterestRow({ type, m }: { type: ContentTypeInfo; m: ModelState }) {
  const { t } = useTranslation("model");
  const changed = useModelsChanged(type.id, { lists: true });
  const train = async () => {
    unwrap(await api.POST("/api/types/{type}/model/train", { params: { path: { type: type.id } } }));
    await changed();
  };
  const choose = useMutation({
    mutationFn: async (scorer: string) => {
      ensureOk(await api.PUT("/api/types/{type}/model/interest-scorer", { params: { path: { type: type.id } }, body: { scorer } }));
    },
    onSuccess: () => changed(),
  });
  const methods = m.methods ?? [];
  return (
    <ModelRow
      m={m}
      title={t("ModelsScreen.interest")}
      about={t("ModelsScreen.interestHint")}
      learnt={
        m.items !== undefined
          ? t("ModelsScreen.marks", { count: m.items, interesting: m.answers?.["3"] ?? 0, neutral: m.answers?.["2"] ?? 0, dull: m.answers?.["1"] ?? 0 })
          : undefined
      }
      choice={
        <MethodChoice
          bare
          label={t("ModelsScreen.method")}
          value={m.method}
          options={methods.map((id) => ({ id, title: scorerTitle(id) }))}
          busy={m.running || choose.isPending}
          onChange={(s) => choose.mutate(s)}
        />
      }
      actions={
        <>
          {methods.length > 1 && (
            <ScorerComparisonDialog type={type} interest current={m.method ?? ""} onChoose={(s) => choose.mutate(s)} busy={m.running || choose.isPending} />
          )}
          <AsyncButton size="sm" variant="outline" onClick={train} disabled={m.running} icon={<RefreshCwIcon />}>
            {t("ModelsScreen.retrain")}
          </AsyncButton>
        </>
      }
    />
  );
}
