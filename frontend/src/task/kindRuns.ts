import type { QueuedTask } from "@/api/client";

/** What runs of a kind and how it stands: one runs, some wait or are planned, or every one is done. */
export type RunState = "RUNNING" | "WAITING" | "DONE";

/**
 * A kind as it runs for one content type, and for one of its sites or none (owner, 2026-12-15: "for different types show
 * their own time"): what its works in the queue say — running since when, or waiting —, its last run, and as of when its
 * values are current.
 */
export type KindRun = {
  type?: string;
  source?: string;
  state: RunState;
  since?: string;
  currentAsOf?: string;
  last?: QueuedTask;
};

const RANK: Record<RunState, number> = { DONE: 0, WAITING: 1, RUNNING: 2 };

/**
 * Of every kind, its runs by type and site, ordered so: of the works in the queue not done — one running, some waiting
 * or planned — and of the last run of each ([lastRuns]); a type or a site a kind never ran for and has nothing to do of,
 * none. Current as of the earliest time its works tell.
 */
export function runsOf(works: QueuedTask[], lastRuns: QueuedTask[]): Map<string, KindRun[]> {
  const byKind = new Map<string, Map<string, KindRun>>();
  const runOf = (w: QueuedTask): KindRun => {
    const runs = byKind.get(w.what) ?? new Map<string, KindRun>();
    byKind.set(w.what, runs);
    const key = `${w.type ?? ""}|${w.source ?? ""}`;
    const run = runs.get(key) ?? { type: w.type ?? undefined, source: w.source ?? undefined, state: "DONE" };
    runs.set(key, run);
    return run;
  };
  for (const w of works) {
    // The works done are told by the last runs of every kind, the queue's being only the last few of all
    if (w.state === "FINISHED") continue;
    const run = runOf(w);
    const state: RunState = w.state === "RUNNING" ? "RUNNING" : "WAITING";
    if (RANK[state] > RANK[run.state]) run.state = state;
    if (state === "RUNNING") run.since = w.since;
    run.currentAsOf = earliest(run.currentAsOf, w.currentAsOf ?? undefined);
  }
  for (const w of lastRuns) {
    const run = runOf(w);
    run.last = w;
    run.currentAsOf = earliest(run.currentAsOf, w.currentAsOf ?? undefined);
  }
  const ordered = (runs: KindRun[]) =>
    runs.sort((a, b) => (a.type ?? "").localeCompare(b.type ?? "") || (a.source ?? "").localeCompare(b.source ?? ""));
  return new Map([...byKind].map(([kind, runs]) => [kind, ordered([...runs.values()])]));
}

/** A line of a kind's box: of a type, of one of its sites where the sites of the type differ, and its run. */
export type RunLine = { type?: string; source?: string; run: KindRun };

/**
 * The lines of a kind's box: a line a type, its sites one, if every site of it is [told] alike; a line a site where they
 * differ.
 */
export function linesOf(runs: KindRun[], told: (run: KindRun) => string): RunLine[] {
  const types = [...new Set(runs.map((r) => r.type))];
  return types.flatMap((type) => {
    const of = runs.filter((r) => r.type === type);
    const alike = new Set(of.map(told)).size === 1;
    return alike ? [{ type, run: of[0] }] : of.map((run) => ({ type, source: run.source, run }));
  });
}

/** Of two moments, the earlier; of one, it. */
function earliest(a: string | undefined, b: string | undefined): string | undefined {
  if (!a || !b) return a ?? b;
  return new Date(a).getTime() <= new Date(b).getTime() ? a : b;
}
