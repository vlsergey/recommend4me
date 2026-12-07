import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { SearchCheckIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, ensureOk, type ContentTypeInfo, type ModelState } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { number } from "@/i18n/format";
import { label, scorerTitle, sourceTitle } from "@/i18n/label";
import { cn } from "@/lib/utils";
import { FacetComparisonDialog } from "./FacetComparisonDialog";
import { lossText, QualityShown, qualityText } from "./modelQuality";
import { AutoChanges, FittedLine, MethodChoice, StatusMark, statusOf } from "./ModelRow";
import { settingsText, TriedSettings } from "./TriedSettings";
import { useModelsChanged } from "./useModel";

/** The model of a facet of a source: it names both, as every facet's model does. */
export type FieldModel = ModelState & { source: string; facet: string };

export function isFieldModel(m: ModelState): m is FieldModel {
  return m.kind === "FACET" && m.source !== undefined && m.facet !== undefined;
}

/** A facet's name: its label's words, its key of none. */
const fieldTitle = (m: FieldModel) => (m.labelKey ? label(m.labelKey) : m.facet);

/** Every value of [of] once, in the order first met. */
const distinct = <T,>(models: FieldModel[], of: (m: FieldModel) => T) => [...new Set(models.map(of))];

/** How many models learn with every method — or read the line of characters every way —, the most first: "Bilinear — 57". */
function tally(ids: (string | undefined)[]): string {
  const counts = new Map<string, number>();
  for (const id of ids) if (id) counts.set(id, (counts.get(id) ?? 0) + 1);
  return [...counts]
    .sort((a, b) => b[1] - a[1])
    .map(([id, n]) => `${scorerTitle(id)} — ${number(n)}`)
    .join(", ");
}

/**
 * THE MODELS OF THE FIELDS OF THE SITES AS ONE TABLE (docs/models-screen.md): a row a field, a column a site, a cell
 * how many works its model learnt from and the loss it holds out — a field's models of every site side by side, one of
 * a few works seen at once —; the methods they learn with told once over it, not in every cell; a cell pressed opens
 * the window of its model. A table too wide scrolls in itself, its first column standing.
 */
export function FieldModels({ type, models }: { type: ContentTypeInfo; models: FieldModel[] }) {
  const { t } = useTranslation("model");
  const [opened, setOpened] = useState<string | null>(null);
  const sources = distinct(models, (m) => m.source);
  const facets = distinct(models, (m) => m.facet);
  const at = new Map(models.map((m) => [`${m.source}\u0000${m.facet}`, m]));
  const open = models.find((m) => m.id === opened);
  const casts = tally(models.map((m) => m.cast));
  return (
    <section className="flex flex-col gap-2">
      <div className="flex flex-col gap-0.5">
        <h2 className="text-base font-semibold">{t("ModelsScreen.fields")}</h2>
        <p className="text-xs text-muted-foreground">
          {t("ModelsScreen.fieldsMethods", { methods: tally(models.map((m) => m.method)) })}
          {casts && ` · ${t("ModelsScreen.fieldsCasts", { casts })}`}
        </p>
        <p className="text-xs text-muted-foreground">{t("ModelsScreen.fieldsHint")}</p>
      </div>
      <div className="overflow-x-auto rounded-lg border">
        <table className="w-full text-sm">
          <thead className="bg-muted/60 text-xs text-muted-foreground">
            <tr>
              <th className="sticky left-0 bg-muted px-3 py-2 text-left font-medium" />
              {sources.map((s) => (
                <th key={s} className="px-2 py-2 text-right font-medium whitespace-nowrap">
                  {sourceTitle(s)}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {facets.map((facet) => {
              const first = models.find((m) => m.facet === facet);
              return (
                <tr key={facet} className="border-t">
                  <th scope="row" className="sticky left-0 bg-card px-3 py-1 text-left font-medium whitespace-nowrap">
                    {first ? fieldTitle(first) : facet}
                  </th>
                  {sources.map((s) => {
                    const m = at.get(`${s}\u0000${facet}`);
                    return <td key={s} className="p-0.5 text-right">{m && <FieldCell m={m} onOpen={() => setOpened(m.id)} />}</td>;
                  })}
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      {open && <FieldModelDialog type={type} m={open} onClose={() => setOpened(null)} />}
    </section>
  );
}

/** A cell of the table: how many works the model learnt from and its loss; being fitted or never fitted, so said. */
function FieldCell({ m, onOpen }: { m: FieldModel; onOpen: () => void }) {
  const { t } = useTranslation("model");
  const status = statusOf(m);
  return (
    <button
      type="button"
      onClick={onOpen}
      className="flex w-full items-center justify-end gap-1.5 rounded-md px-2 py-1.5 whitespace-nowrap tabular-nums hover:bg-muted"
      title={m.quality ? qualityText(m.quality.measure, m.quality.value, m.quality.error) : undefined}
    >
      {status === "running" && <StatusMark status={status} />}
      {m.fittedAt === undefined ? (
        <span className="text-xs text-muted-foreground">{status === "running" ? t("ModelsScreen.status.running") : t("ModelsScreen.status.notFitted")}</span>
      ) : (
        <>
          <span className="font-semibold">{number(m.items ?? 0)}</span>
          <span className="text-muted-foreground">·</span>
          <span className={cn(m.quality ? "" : "text-muted-foreground")}>{m.quality ? lossText(m.quality.value) : "—"}</span>
        </>
      )}
    </button>
  );
}

/**
 * THE WINDOW OF A FIELD'S MODEL: when and how long it was fitted, its loss, what it learnt from; its suggester chosen
 * among those installed and compared, and of a field read off the site's line of characters and pairings the way the
 * line is read; its settings searched anew from scratch on asking, the settings chosen and tried. Drawn of the model as
 * the page reads it again: a fitting it asked for shows as it goes.
 */
function FieldModelDialog({ type, m, onClose }: { type: ContentTypeInfo; m: FieldModel; onClose: () => void }) {
  const { t } = useTranslation("model");
  const changed = useModelsChanged(type.id);
  const path = { type: type.id, source: m.source, facet: m.facet };
  const choose = useMutation({
    mutationFn: async (method: string) => {
      ensureOk(await api.PUT("/api/types/{type}/models/facets/{source}/{facet}/method", { params: { path }, body: { method } }));
    },
    onSuccess: () => changed(),
  });
  const chooseCast = useMutation({
    mutationFn: async (method: string) => {
      ensureOk(await api.PUT("/api/types/{type}/models/facets/{source}/{facet}/cast", { params: { path }, body: { method } }));
    },
    onSuccess: () => changed(),
  });
  const search = async () => {
    ensureOk(await api.POST("/api/types/{type}/models/facets/{source}/{facet}/search", { params: { path } }));
    await changed();
  };
  const title = fieldTitle(m);
  const fitted = m.fittedAt !== undefined;
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-h-[90vh] max-w-2xl overflow-y-auto">
        <DialogHeader>
          <DialogTitle className="flex items-center gap-2">
            <StatusMark status={statusOf(m)} />
            {t("ModelsScreen.fieldTitle", { field: title, source: sourceTitle(m.source) })}
          </DialogTitle>
          <DialogDescription>
            <FittedLine m={m} />
            {m.items !== undefined && ` · ${t("ModelsScreen.works", { count: m.items })}, ${t("ModelsScreen.values", { count: m.values ?? 0 })}`}
          </DialogDescription>
        </DialogHeader>
        <div className="flex min-w-0 flex-col gap-4">
        {m.quality && <QualityShown q={m.quality} />}
        <div className="flex flex-col gap-2">
          <MethodChoice
            label={t("ModelsScreen.method")}
            value={m.method}
            options={(m.methods ?? []).map((id) => ({ id, title: scorerTitle(id) }))}
            busy={m.running || choose.isPending}
            onChange={(method) => choose.mutate(method)}
          />
          {(m.casts ?? []).length > 0 && (
            <MethodChoice
              label={t("ModelsScreen.cast")}
              hint={t("ModelsScreen.castHint")}
              value={m.cast}
              options={(m.casts ?? []).map((id) => ({ id, title: scorerTitle(id) }))}
              busy={m.running || chooseCast.isPending}
              onChange={(method) => chooseCast.mutate(method)}
            />
          )}
        </div>
        <div className="flex flex-wrap items-center gap-1">
          {(m.methods ?? []).length > 1 && (
            <FacetComparisonDialog
              type={type}
              source={m.source}
              facet={m.facet}
              title={title}
              current={m.method}
              onChoose={(method) => choose.mutate(method)}
              busy={m.running || choose.isPending}
            />
          )}
          <AsyncButton size="sm" variant="outline" onClick={search} disabled={m.running} icon={<SearchCheckIcon />} title={t("ModelsScreen.searchHint")}>
            {t("ModelsScreen.search")}
          </AsyncButton>
        </div>
        {fitted && (
          <ul className="flex flex-wrap gap-x-4 gap-y-1 text-sm">
            {Object.keys(m.settings).length > 0 && (
              <li className="tabular-nums">
                {t("ModelsScreen.chosen")} {settingsText(m.settings, t("ModelsScreen.parameter"))}
              </li>
            )}
            <li className="text-muted-foreground">{m.fromScratch === false ? t("ModelsScreen.walkedOn") : t("ModelsScreen.fromScratch")}</li>
            <AutoChanges m={m} />
          </ul>
        )}
        {m.tried.length > 0 && <TriedSettings m={m} />}
        </div>
      </DialogContent>
    </Dialog>
  );
}
