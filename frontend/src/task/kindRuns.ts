import type { TaskRow } from "@/api/client";

/** How a row of the queue stands: it runs, it is planned or waits its turn, or it is done. */
export type RunState = "RUNNING" | "WAITING" | "DONE";

/** How a row stands: running whatever else it is, else planned, else done. */
export function stateOf(row: TaskRow): RunState {
  if (row.running) return "RUNNING";
  return row.planned ? "WAITING" : "DONE";
}

/**
 * Of a task over the works, as of when its stage's values of every work are current: the date its next run goes on from.
 * Of another, nothing — its anchor is since when it is planned.
 */
export function currentAsOf(row: TaskRow): string | undefined {
  return row.inPortions ? (row.nextAnchor ?? undefined) : undefined;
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
