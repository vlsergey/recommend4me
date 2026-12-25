import type { TaskRow } from "@/api/client";
import { intlTag } from "@/i18n/i18n";

/** How a row of the queue stands: it runs, it is planned or waits its turn, or it is done. */
export type RunState = "RUNNING" | "WAITING" | "DONE";

/** How a row stands: running whatever else it is, else planned, else done. */
export function stateOf(row: TaskRow): RunState {
  if (row.running) return "RUNNING";
  return row.planned ? "WAITING" : "DONE";
}

export function ranked(row: TaskRow): boolean {
  return row.what === "predictWorksByGrade" || row.what === "predictWorksByInterest";
}

/** The previous prediction at the inclusive upper bound of the next batch. Zero is a valid bound. */
export function scoreBoundary(row: TaskRow): string | undefined {
  if (!ranked(row) || row.nextAnchor == null) return undefined;
  const style = row.what === "predictWorksByInterest" ? "percent" : "decimal";
  return `≤ ${Number(row.nextAnchor).toLocaleString(intlTag(), { style, maximumFractionDigits: 3 })}`;
}

/** Only a chronological task advances the date through which the stage is current. */
export function currentAsOf(row: TaskRow): string | undefined {
  return row.inPortions && !ranked(row) ? (row.nextAnchor ?? undefined) : undefined;
}

/** How long a run is expected to take: the mean of the last three runs not given up; nothing of one never run. */
export function expectedOf(row: TaskRow): number | undefined {
  const last = row.durations.slice(0, 3);
  return last.length > 0 ? last.reduce((s, d) => s + d, 0) / last.length : undefined;
}

/** Of every kind, its rows — common, of a type, of a site — by type and site. */
export function rowsByKind(rows: TaskRow[]): Map<string, TaskRow[]> {
  const byKind = new Map<string, TaskRow[]>();
  for (const row of rows) byKind.set(row.what, [...(byKind.get(row.what) ?? []), row]);
  for (const of of byKind.values()) of.sort((a, b) => (a.type ?? "").localeCompare(b.type ?? "") || (a.source ?? "").localeCompare(b.source ?? ""));
  return byKind;
}

/** A line of a kind's box: of a type or common, of one of its sites where the sites of the type differ, and its row. */
export type RunLine = { type?: string; source?: string; row: TaskRow };

/**
 * The lines of a kind's box: a line a type, its sites one, if every site of it is [told] alike; a line a site where they
 * differ.
 */
export function linesOf(rows: TaskRow[], told: (row: TaskRow) => string): RunLine[] {
  const types = [...new Set(rows.map((r) => r.type ?? undefined))];
  return types.flatMap((type) => {
    const of = rows.filter((r) => (r.type ?? undefined) === type);
    const alike = new Set(of.map(told)).size === 1;
    return alike ? [{ type, row: of[0] }] : of.map((row) => ({ type, source: row.source ?? undefined, row }));
  });
}
