import { useTranslation } from "react-i18next";
import type { ModelState, ModelTrial } from "@/api/client";
import { duration, number } from "@/i18n/format";
import { cn } from "@/lib/utils";
import { QUALITY, qualityText } from "./modelQuality";

type Words = (key: "ModelsScreen.seconds" | "ModelsScreen.minutesSeconds", options: Record<string, unknown>) => string;

/** How long a fitting took, to the second — a minute or more as minutes and seconds, a long one as the coarse duration. */
export function took(millis: number, t: Words): string {
  const seconds = millis / 1000;
  if (seconds < 60) return t("ModelsScreen.seconds", { value: number(Number(seconds.toPrecision(seconds < 10 ? 2 : 3))) });
  if (seconds < 3600) return t("ModelsScreen.minutesSeconds", { minutes: Math.floor(seconds / 60), seconds: Math.round(seconds % 60) });
  return duration(seconds);
}

/** The settings by their names: "parameter = 0.01", "r = 16 · λ = 0.1" — the scorer's one parameter by the interface's word. */
export function settingsText(settings: Record<string, string>, parameter: string): string {
  return Object.entries(settings)
    .map(([k, v]) => `${k === "parameter" ? parameter : k} = ${shortNumber(v)}`)
    .join(" · ");
}

/** A setting's value as a number reads: 1.0E-4 as 0.0001, 0.30000000000000004 as 0.3. */
function shortNumber(v: string): string {
  const n = Number(v);
  return Number.isFinite(n) ? String(Number(n.toPrecision(4))) : v;
}

/** THE SETTINGS THE SEARCH TRIED, in the order it tried them, the chosen one marked: the quality each held out, how long it took. */
export function TriedSettings({ m }: { m: ModelState }) {
  const { t } = useTranslation("model");
  const measure = m.quality?.measure ?? "CONCORDANCE";
  const chosen = (trial: ModelTrial) => Object.entries(m.settings).every(([k, v]) => trial.settings[k] === v);
  const timed = m.tried.some((r) => r.millis !== undefined);
  return (
    <section className="flex flex-col gap-1">
      <h4 className="text-xs font-medium text-muted-foreground">{t("ModelsScreen.tried", { count: m.tried.length })}</h4>
      <div className="overflow-x-auto rounded-lg border">
        <table className="w-full text-sm">
          <thead className="bg-muted/60 text-xs text-muted-foreground">
            <tr>
              <th className="px-3 py-1.5 text-left font-medium">{t("ModelsScreen.setting")}</th>
              <th className="px-3 py-1.5 text-right font-medium">{t(QUALITY[measure].name)}</th>
              {timed && <th className="px-3 py-1.5 text-right font-medium">{t("ModelsScreen.time")}</th>}
            </tr>
          </thead>
          <tbody>
            {m.tried.map((r, i) => (
              // biome-ignore lint/suspicious/noArrayIndexKey: the search's trials in the order made, never reordered; a walk on from the last fit may try one setting again
              <tr key={i} className={cn("border-t", chosen(r) && "bg-yes/10 font-medium")}>
                <td className="px-3 py-1 tabular-nums">{settingsText(r.settings, t("ModelsScreen.parameter"))}</td>
                <td className="px-3 py-1 text-right whitespace-nowrap tabular-nums">{qualityText(measure, r.value, r.error)}</td>
                {timed && <td className="px-3 py-1 text-right tabular-nums">{r.millis !== undefined ? took(r.millis, t) : ""}</td>}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}
