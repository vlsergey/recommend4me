import { useMutation } from "@tanstack/react-query";
import { RefreshCwIcon, SearchCheckIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, ensureOk, type ContentTypeInfo, type ModelState } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { number } from "@/i18n/format";
import { scorerTitle } from "@/i18n/label";
import { MethodChoice, ModelRow } from "./ModelRow";
import { PairComparisonDialog } from "./PairComparisonDialog";
import { useModelsChanged } from "./useModel";

/** The answers the models of the pairs of works learn from, in the order of the buttons of the pairs. */
const PAIR_ANSWERS = ["SAME", "DIFFERENT", "SERIES", "TRANSLATION", "PARTIAL"] as const;

/** The answers the model of the authors' pairs learns from: the authors merged, those told apart. */
const AUTHOR_PAIR_ANSWERS = ["SAME", "DIFFERENT"] as const;

/**
 * THE MODELS OF THE PAIRS OF WORKS AS A ROW — of one work and of one series —, their chances told by a scorer as the
 * grades and interest are (the pairs looked for by the plugin of pairs): the scorer chosen among those installed and
 * compared, the answers they learnt from by the word, fitted again or the pairs looked for anew on asking.
 */
export function PairsRow({ type, m }: { type: ContentTypeInfo; m: ModelState }) {
  const { t } = useTranslation("model");
  const changed = useModelsChanged(type.id);
  const choose = useMutation({
    mutationFn: async (method: string) => {
      ensureOk(await api.PUT("/api/types/{type}/models/pairs/method", { params: { path: { type: type.id } }, body: { method } }));
    },
    onSuccess: () => changed(),
  });
  const fit = async () => {
    ensureOk(await api.POST("/api/types/{type}/models/pairs/fit", { params: { path: { type: type.id } } }));
    await changed();
  };
  const search = async () => {
    ensureOk(await api.POST("/api/types/{type}/duplicates/search", { params: { path: { type: type.id } } }));
    await changed();
  };
  const answers = m.answers ?? {};
  const byWord = PAIR_ANSWERS.filter((a) => answers[a]).map((a) => `${t(`ModelsScreen.answer.${a}`)} ${number(answers[a])}`);
  return (
    <ModelRow
      m={m}
      title={t("ModelsScreen.pairs")}
      about={t("ModelsScreen.pairsHint")}
      learnt={m.items !== undefined ? t("ModelsScreen.answers", { count: m.items }) : undefined}
      notes={byWord.length ? [byWord.join(", ")] : []}
      choice={
        <MethodChoice
          bare
          label={t("ModelsScreen.method")}
          hint={t("ModelsScreen.pairMethodHint")}
          value={m.method}
          options={(m.methods ?? []).map((id) => ({ id, title: scorerTitle(id) }))}
          busy={m.running || choose.isPending}
          onChange={(id) => choose.mutate(id)}
        />
      }
      actions={
        <>
          <PairComparisonDialog type={type} which="pairs" current={m.method} onChoose={(id) => choose.mutate(id)} busy={m.running || choose.isPending} />
          <AsyncButton size="sm" variant="outline" onClick={fit} disabled={m.running} icon={<RefreshCwIcon />} title={t("ModelsScreen.pairFitHint")}>
            {t("ModelsScreen.retrain")}
          </AsyncButton>
          <AsyncButton size="sm" variant="outline" onClick={search} disabled={m.running} icon={<SearchCheckIcon />} title={t("ModelsScreen.pairSearchHint")}>
            {t("ModelsScreen.pairSearch")}
          </AsyncButton>
        </>
      }
    />
  );
}

/**
 * THE MODEL OF THE PAIRS OF AUTHORS AS A ROW — that two are one person —, by a scorer as the grades, interest and the
 * pairs of works are, the authors giving their own features: the scorer chosen among those installed (the authors'
 * duplicates looked for anew by it) and compared, the answers it learnt from — the authors merged, those told apart —,
 * fitted as the authors' duplicates are looked for anew.
 */
export function AuthorPairsRow({ type, m }: { type: ContentTypeInfo; m: ModelState }) {
  const { t } = useTranslation("model");
  const changed = useModelsChanged(type.id);
  const choose = useMutation({
    mutationFn: async (method: string) => {
      ensureOk(await api.PUT("/api/types/{type}/models/authorPairs/method", { params: { path: { type: type.id } }, body: { method } }));
    },
    onSuccess: () => changed(),
  });
  const search = async () => {
    ensureOk(await api.POST("/api/types/{type}/authors/search", { params: { path: { type: type.id } } }));
    await changed();
  };
  const answers = m.answers ?? {};
  const byWord = AUTHOR_PAIR_ANSWERS.filter((a) => answers[a]).map((a) => `${t(`ModelsScreen.authorAnswer.${a}`)} ${number(answers[a])}`);
  return (
    <ModelRow
      m={m}
      title={t("ModelsScreen.authorPairs")}
      about={t("ModelsScreen.authorPairsHint")}
      learnt={m.items !== undefined ? t("ModelsScreen.answers", { count: m.items }) : undefined}
      notes={byWord.length ? [byWord.join(", ")] : []}
      choice={
        <MethodChoice
          bare
          label={t("ModelsScreen.method")}
          hint={t("ModelsScreen.authorPairMethodHint")}
          value={m.method}
          options={(m.methods ?? []).map((id) => ({ id, title: scorerTitle(id) }))}
          busy={m.running || choose.isPending}
          onChange={(id) => choose.mutate(id)}
        />
      }
      actions={
        <>
          <PairComparisonDialog type={type} which="authorPairs" current={m.method} onChoose={(id) => choose.mutate(id)} busy={m.running || choose.isPending} />
          <AsyncButton size="sm" variant="outline" onClick={search} disabled={m.running} icon={<SearchCheckIcon />} title={t("ModelsScreen.authorPairSearchHint")}>
            {t("ModelsScreen.pairSearch")}
          </AsyncButton>
        </>
      }
    />
  );
}
