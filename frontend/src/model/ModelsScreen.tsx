import { BrainCircuitIcon, Loader2Icon } from "lucide-react";
import { useTranslation } from "react-i18next";
import type { UseQueryResult } from "@tanstack/react-query";
import type { ContentTypeInfo, ModelState } from "@/api/client";
import { Refreshable } from "@/components/Refreshable";
import { typeTitle } from "@/contenttype/types";
import { usePluginNamespaces } from "@/i18n/usePluginNamespaces";
import { cn } from "@/lib/utils";
import { SearchModelRow } from "@/search/SearchModel";
import { FandomLikenessRow } from "./FandomLikeness";
import { FieldModels, isFieldModel } from "./FieldModels";
import { GradeRow } from "./GradeModel";
import { InterestRow } from "./InterestModel";
import { MODEL_ROWS } from "./ModelRow";
import { AuthorPairsRow, PairsRow } from "./PairModels";
import { modelsReading } from "./useModel";

/**
 * THE MODELS OF A CONTENT TYPE (docs/models-screen.md), in two parts. The models of the user's answers — the grades,
 * interest, the pairs of works, the pairs of authors, the likeness of the fandoms' names, the search —, a row each,
 * every one alike: where it stands, what it learnt from and when, its method, its quality, its actions, its details
 * unfolded on asking. The models of the fields of every site as one table, a field a row and a site a column, a cell
 * opening the window of its model. The works in the background are on a screen of their own
 * ([TasksScreen][@/task/TasksScreen]).
 */
export function ModelsScreen({ type }: { type: ContentTypeInfo }) {
  const { t } = useTranslation("model");
  return (
    <main className="mx-auto flex max-w-6xl flex-col gap-6 px-4 py-6">
      <Refreshable
        id="models"
        read={modelsReading(type.id)}
        also={[["model", type.id]]}
      >
        {(models, controls) => (
          <>
            <header className="flex flex-col gap-1">
              <h1 className="flex items-center gap-2 text-xl font-semibold">
                <BrainCircuitIcon className="size-5" /> {t("ModelsScreen.title", { type: typeTitle(type.id).toLowerCase() })}
                <span className="ml-auto">{controls}</span>
              </h1>
              <p className="text-sm text-muted-foreground">{t("ModelsScreen.description")}</p>
            </header>
            <Models type={type} models={models} />
          </>
        )}
      </Refreshable>
    </main>
  );
}

/** The models as read: the rows of the models of the user's answers, then the table of the fields' models. */
function Models({ type, models }: { type: ContentTypeInfo; models: UseQueryResult<ModelState[]> }) {
  const { t } = useTranslation("model");
  const list = models.data ?? [];
  // The methods', the ways of reading the casts' and the sources' titles are their own words: drawn anew once read
  usePluginNamespaces([
    ...new Set(list.flatMap((m) => [...(m.methods ?? []), ...(m.casts ?? []), ...(m.source ? [m.source] : [])])),
  ]);
  const of = (kind: string) => list.find((m) => m.kind === kind);
  const grade = of("GRADE");
  const interest = of("INTEREST");
  const pairs = of("PAIRS");
  const authorPairs = of("AUTHOR_PAIRS");
  const fandoms = of("FANDOMS");
  const search = of("SEARCH");
  const fields = list.filter(isFieldModel);

  return (
    <>
      {models.isLoading && <Loader2Icon className="size-5 animate-spin text-muted-foreground" />}
      {models.isError && <p className="text-sm text-destructive">{t("ModelsScreen.loadError", { error: models.error.message })}</p>}
      {(grade || interest || pairs || authorPairs || fandoms || search) && (
        <section className="flex flex-col gap-2">
          <h2 className="text-base font-semibold">{t("ModelsScreen.answerModels")}</h2>
          <div className={cn(MODEL_ROWS, "rounded-lg border bg-card")}>
            {grade && <GradeRow type={type} m={grade} />}
            {interest && <InterestRow type={type} m={interest} />}
            {pairs && <PairsRow type={type} m={pairs} />}
            {authorPairs && <AuthorPairsRow type={type} m={authorPairs} />}
            {fandoms && <FandomLikenessRow type={type} m={fandoms} />}
            {search && <SearchModelRow type={type} m={search} />}
          </div>
          <StatusLegend />
        </section>
      )}
      {fields.length > 0 && <FieldModels type={type} models={fields} />}
    </>
  );
}

/** What the marks of the rows' status tell. */
function StatusLegend() {
  const { t } = useTranslation("model");
  return (
    <p className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-muted-foreground">
      <span className="flex items-center gap-1.5">
        <span className="size-2.5 rounded-full bg-yes" /> {t("ModelsScreen.status.fresh")}
      </span>
      <span className="flex items-center gap-1.5">
        <span className="size-2.5 rounded-full bg-maybe" /> {t("ModelsScreen.status.stale")}
      </span>
      <span className="flex items-center gap-1.5">
        <span className="size-2.5 rounded-full bg-muted-foreground/40" /> {t("ModelsScreen.status.notFitted")}
      </span>
      <span className="flex items-center gap-1.5">
        <Loader2Icon className="size-3.5" /> {t("ModelsScreen.status.running")}
      </span>
      <span className="flex items-center gap-1.5">
        <span className="h-3 w-0.5 bg-maybe" /> {t("ModelsScreen.baselineMark")}
      </span>
    </p>
  );
}
