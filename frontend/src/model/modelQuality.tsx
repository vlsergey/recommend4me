import { useTranslation } from "react-i18next";
import type { ModelState } from "@/api/client";
import { intlTag } from "@/i18n/i18n";

export type Quality = NonNullable<ModelState["quality"]>;

/** The words of every measure of quality: its name and what it tells. */
export const QUALITY = {
  CONCORDANCE: { name: "ModelsScreen.quality.CONCORDANCE", hint: "ModelsScreen.quality.CONCORDANCE.hint" },
  AUC: { name: "ModelsScreen.quality.AUC", hint: "ModelsScreen.quality.AUC.hint" },
  LOSS: { name: "ModelsScreen.quality.LOSS", hint: "ModelsScreen.quality.LOSS.hint" },
  NDCG: { name: "ModelsScreen.quality.NDCG", hint: "ModelsScreen.quality.NDCG.hint" },
} as const;

/** A number of [digits] decimals as the language writes it. */
const fixed = (n: number, digits: number) => n.toLocaleString(intlTag(), { minimumFractionDigits: digits, maximumFractionDigits: digits });

/**
 * The decimals a share in percent is written with: as many as its error needs to show one digit of its own, two at
 * most — a model ordering 99.91 ± 0.05 % of its pairs was "100 ± 0 %"; one without an error, one decimal.
 */
function percentDigits(error: number | undefined): number {
  if (error === undefined) return 1;
  const points = error * 100;
  return points >= 1 ? 0 : points >= 0.1 ? 1 : 2;
}

/**
 * A loss as it reads: two significant digits, a small one with its power of ten — 8.1·10⁻⁴, not 0.0008; nought as
 * nought.
 */
export function lossText(value: number): string {
  if (value === 0) return "0";
  if (Math.abs(value) >= 0.01) return Number(value.toPrecision(2)).toLocaleString(intlTag());
  const power = Math.floor(Math.log10(Math.abs(value)));
  const mantissa = Number((value / 10 ** power).toPrecision(2));
  return `${mantissa.toLocaleString(intlTag())}·10${superscript(power)}`;
}

const SUPERSCRIPT: Record<string, string> = { "-": "⁻", 0: "⁰", 1: "¹", 2: "²", 3: "³", 4: "⁴", 5: "⁵", 6: "⁶", 7: "⁷", 8: "⁸", 9: "⁹" };
const superscript = (n: number) => [...String(n)].map((c) => SUPERSCRIPT[c] ?? c).join("");

/** A value of quality with its error as its measure is written: a share as a percent, a loss as it reads, NDCG of two digits. */
export function qualityText(measure: Quality["measure"], value: number, error?: number): string {
  if (measure === "LOSS") return `${lossText(value)}${error !== undefined ? ` ± ${lossText(error)}` : ""}`;
  if (measure === "NDCG") return `${fixed(value, 2)}${error !== undefined ? ` ± ${fixed(error, 2)}` : ""}`;
  const digits = percentDigits(error);
  return `${fixed(value * 100, digits)}${error !== undefined ? ` ± ${fixed(error * 100, digits)}` : ""} %`;
}

/** Of a share (every measure but the loss), where it stands on 0..1: a bar of it can be drawn. */
const isShare = (measure: Quality["measure"]) => measure !== "LOSS";

/**
 * THE QUALITY OF A MODEL: its measure's name and its value with the error the held-out parts give, and of a share a bar
 * of it — the error a lighter band around its end, the baseline (one encoder, one reranker) a mark on it.
 */
export function QualityShown({ q, baseline }: { q: Quality; baseline?: Quality }) {
  const { t } = useTranslation("model");
  const words = QUALITY[q.measure];
  const at = (v: number) => `${Math.min(100, Math.max(0, v * 100))}%`;
  return (
    <div className="flex min-w-0 flex-col gap-1" title={t(words.hint)}>
      <span className="text-sm font-semibold whitespace-nowrap tabular-nums">
        {t(words.name)} {qualityText(q.measure, q.value, q.error)}
      </span>
      {isShare(q.measure) && (
        <div className="relative h-1.5 rounded-full bg-muted">
          <div className="absolute inset-y-0 left-0 rounded-full bg-foreground/60" style={{ width: at(q.value) }} />
          {q.error !== undefined && q.error > 0 && (
            <div
              className="absolute inset-y-0 bg-foreground/25"
              style={{ left: at(q.value - q.error), width: `calc(${at(q.value + q.error)} - ${at(q.value - q.error)})` }}
            />
          )}
          {baseline && (
            <div
              className="absolute -top-1 h-3.5 w-0.5 -translate-x-1/2 bg-maybe"
              style={{ left: at(baseline.value) }}
              title={t("ModelsScreen.baseline", { value: qualityText(baseline.measure, baseline.value) })}
            />
          )}
        </div>
      )}
    </div>
  );
}
