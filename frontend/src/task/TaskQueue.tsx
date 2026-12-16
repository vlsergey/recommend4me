import { type UseQueryResult, useQueryClient } from "@tanstack/react-query";
import { ClockIcon, ListOrderedIcon, Loader2Icon, PauseIcon, PlayIcon, ZapIcon } from "lucide-react";
import { useEffect } from "react";
import { useTranslation } from "react-i18next";
import { api, unwrap, type Queue, type TaskPlanned, type TaskRow } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { type Reading, RefreshableSection } from "@/components/Refreshable";
import { typeTitle } from "@/contenttype/types";
import { ago, duration, formatTime, number } from "@/i18n/format";
import { currentAsOf, expectedOf } from "./kindRuns";
import { label, sourceTitle } from "@/i18n/label";
import { cn } from "@/lib/utils";

/** The reading of the queue of the computations: of the list and of the graph of its kinds alike. */
export const TASKS_READING: Reading<Queue> = {
  queryKey: ["tasks"],
  queryFn: async () => unwrap(await api.GET("/api/tasks")),
};

/**
 * THE QUEUE OF THE COMPUTATIONS, of its rows — a kind of work and what it is of (#162): the one computing now with when
 * it began and when it is expected to end, then those to come — waiting their turn in its order, then those planned
 * after the quiet that follows the changes that asked for them, by when they are due —, with how long each is expected
 * to take, the mean of its last three runs. Each with why: a grade changed, the user answered on a tag, the pictures
 * came… and how many times each. What was done is told by the graph's boxes (owner, 2026-12-15: no list of it).
 */
export function TaskQueue() {
  const { t } = useTranslation("task");
  return (
    <RefreshableSection
      id="tasks"
      read={TASKS_READING}
      title={
        <>
          <ListOrderedIcon className="size-4" /> {t("TaskQueue.title")}
        </>
      }
      actions={(queue) => queue.data && <PauseButton paused={queue.data.paused} />}
      hint={t("TaskQueue.hint")}
    >
      {(queue) => <QueueTimeline queue={queue} />}
    </RefreshableSection>
  );
}

/** The queue as read: paused or not, failed to read, what runs now and what comes next. */
function QueueTimeline({ queue }: { queue: UseQueryResult<Queue> }) {
  const { t } = useTranslation("task");
  const queryClient = useQueryClient();
  const rows = queue.data?.rows ?? [];
  const paused = queue.data?.paused ?? false;
  // A work ended: the models it may have fitted read anew, not after their own long pause
  const lastEnded = rows.map((r) => r.last?.ended ?? "").sort().at(-1);
  useEffect(() => {
    if (!lastEnded) return;
    void queryClient.invalidateQueries({ queryKey: ["models"] });
    void queryClient.invalidateQueries({ queryKey: ["model"] });
  }, [lastEnded, queryClient]);
  const running = rows.filter((r) => r.running);
  const next = rows.filter((r): r is TaskRow & { planned: TaskPlanned } => !!r.planned).sort((a, b) => order(a.planned, b.planned));
  return (
    <>
      {paused && (
        <p className="flex items-start gap-2 rounded-md bg-maybe/15 px-3 py-2 text-sm text-maybe">
          <PauseIcon className="mt-0.5 size-4 shrink-0" />
          {t("TaskQueue.paused")}
        </p>
      )}
      {queue.isError && <p className="text-sm text-destructive">{t("TaskQueue.loadError", { error: queue.error.message })}</p>}
      {queue.isSuccess && (
        <>
          <h3 className="text-sm font-medium">{t("TaskQueue.running.title")}</h3>
          {running.length === 0 ? (
            <p className="text-sm text-muted-foreground">{t("TaskQueue.nothingRuns")}</p>
          ) : (
            <ul className="flex flex-col divide-y text-sm">
              {running.map((r) => (
                <RowLine key={keyOf(r)} row={r} running />
              ))}
            </ul>
          )}
          <h3 className="text-sm font-medium">{t("TaskQueue.next.title")}</h3>
          {next.length === 0 ? (
            <p className="text-sm text-muted-foreground">{t("TaskQueue.nothingPlanned")}</p>
          ) : (
            <ul className="flex flex-col divide-y text-sm">
              {next.map((r) => (
                <RowLine key={keyOf(r)} row={r} paused={paused} />
              ))}
            </ul>
          )}
        </>
      )}
    </>
  );
}

/** A row of the queue by what it is: its kind, its content type, its source. */
const keyOf = (r: TaskRow) => `${r.what}|${r.type ?? ""}|${r.source ?? ""}`;

/** The order of the works to come: those waiting by their turn, then those planned by when they are due. */
function order(a: TaskPlanned, b: TaskPlanned): number {
  if (a.turn && b.turn) return a.turn - b.turn;
  if (a.turn || b.turn) return a.turn ? -1 : 1;
  return (a.due ?? a.since).localeCompare(b.due ?? b.since);
}

/**
 * Pauses every background work — the card's memory freed — or lets them go on. Shown once the
 * application kept it: the queue's pause put into the queue shown, the queue not read again.
 */
function PauseButton({ paused, className }: { paused: boolean; className?: string }) {
  const { t } = useTranslation("task");
  const queryClient = useQueryClient();
  const press = async () => {
    const kept = unwrap(await api.PUT("/api/tasks/pause", { body: { paused: !paused } }));
    queryClient.setQueryData<Queue>(["tasks"], (q) => q && { ...q, paused: kept.paused });
  };
  return (
    <AsyncButton
      variant={paused ? "default" : "outline"}
      size="sm"
      className={className}
      icon={paused ? <PlayIcon /> : <PauseIcon />}
      title={t(paused ? "TaskQueue.resume.hint" : "TaskQueue.pause.hint")}
      onClick={press}
    >
      {t(paused ? "TaskQueue.resume" : "TaskQueue.pause")}
    </AsyncButton>
  );
}

/**
 * A row of the queue, [running] now or to come: its state, where it waits, what it does and of what, as of when it is
 * current, why, and its times.
 */
function RowLine({ row, running = false, paused = false }: { row: TaskRow; running?: boolean; paused?: boolean }) {
  const { t } = useTranslation("task");
  const { t: named } = useTranslation("background-tasks");
  const planned = running ? undefined : row.planned;
  const of = [
    row.type && typeTitle(row.type),
    row.source && sourceTitle(row.source),
    // A task over the works goes over them a portion at a time; one of the works the user waits for, at once
    row.inPortions && t("TaskQueue.inPortions"),
  ].filter(Boolean);
  const current = currentAsOf(row);
  return (
    <li className="flex flex-wrap items-baseline gap-x-3 gap-y-1 py-1.5">
      <State row={row} running={running} />
      {planned && (
        // Where it waits: the user's first, the background after
        <span
          className={cn("flex items-center gap-1 text-xs", planned.priority === "asked" ? "text-foreground" : "text-muted-foreground")}
          title={t(`Priority.${planned.priority}.hint`)}
        >
          {planned.priority === "asked" && <ZapIcon className="size-3.5" />} {t(`Priority.${planned.priority}`)}
        </span>
      )}
      <span className="font-medium">{named(row.what)}</span>
      {of.length > 0 && <span className="text-muted-foreground">{of.join(" · ")}</span>}
      {current && (
        // Of a task over the works, as of when its stage's values of every work of its scope are current: nearer to
        // now with every portion
        <span className="text-muted-foreground" title={t("TaskQueue.currentAsOf.hint")}>
          {t("TaskQueue.currentAsOf", { time: formatTime(current) })}
        </span>
      )}
      {planned && planned.reasons.length > 0 && (
        <span className="text-muted-foreground">
          {t("TaskQueue.because")} {planned.reasons.map((r) => `${t(`Reason.${r.key}`)}${r.count > 1 ? ` ×${number(r.count)}` : ""}`).join(", ")}
        </span>
      )}
      <span className="ml-auto text-xs text-muted-foreground tabular-nums">{running ? <Running row={row} /> : <Coming row={row} paused={paused} />}</span>
    </li>
  );
}

/**
 * The times of a work running: when it began, the step it is at, and when it is expected to end — by the share it tells
 * done, else by how long its runs usually take.
 */
function Running({ row }: { row: TaskRow }) {
  const { t } = useTranslation("task");
  const run = row.running;
  if (!run) return null;
  const since = new Date(run.since).getTime();
  const expected = expectedOf(row);
  // The step a work of several is at, and what it is of: "fitting the field Genre"
  const step = run.step ? [t(`Step.${run.step}`), run.stepOf && label(run.stepOf)].filter(Boolean).join(" ") : undefined;
  const began = [t("TaskQueue.began", { time: formatTime(run.since), span: span(Date.now() - since, t) }), step].filter(Boolean).join(" · ");
  const done = run.progress ?? undefined;
  if (done !== undefined && done > 0) {
    const elapsed = Date.now() - since;
    const left = (elapsed * (1 - done)) / done;
    return `${began} · ${t("TaskQueue.progress", { percent: Math.floor(done * 100) })} · ${t("TaskQueue.endsIn", { span: span(left, t) })}`;
  }
  if (expected === undefined) return `${began} · ${t("TaskQueue.noEstimate")}`;
  const left = since + expected - Date.now();
  return `${began} · ${left > 0 ? t("TaskQueue.endsIn", { span: span(left, t) }) : t("TaskQueue.longer", { span: span(expected, t) })}`;
}

/**
 * The times of a work to come. Waiting: since when, and how long it will take. Planned: when it is due — one past due
 * waits for the work before it — and how long it will take. While the works are paused: after the pause.
 */
function Coming({ row, paused }: { row: TaskRow; paused: boolean }) {
  const { t } = useTranslation("task");
  const planned = row.planned;
  if (!planned) return null;
  const expectedMillis = expectedOf(row);
  const expected = expectedMillis !== undefined ? t("TaskQueue.expected", { span: span(expectedMillis, t) }) : t("TaskQueue.noEstimate");
  const when = paused
    ? t("TaskQueue.afterPause")
    : planned.turn
      ? t("TaskQueue.waiting", { when: ago(planned.since) })
      : planned.due && new Date(planned.due).getTime() > Date.now()
        ? t("TaskQueue.due", { when: ago(planned.due) })
        : t("TaskQueue.overdue");
  return `${when} · ${expected}`;
}

/** A span to the second — "12 s", "3 min 05 s" — an hour or more as the coarse duration. */
export function span(millis: number, t: (key: "Span.seconds" | "Span.minutesSeconds", options: Record<string, unknown>) => string): string {
  const seconds = Math.max(0, millis) / 1000;
  if (seconds < 60) return t("Span.seconds", { value: number(Number(seconds.toPrecision(seconds < 10 ? 2 : 3))) });
  if (seconds < 3600) return t("Span.minutesSeconds", { minutes: Math.floor(seconds / 60), seconds: String(Math.round(seconds % 60)).padStart(2, "0") });
  return duration(seconds);
}

/** The state of a row as a mark: computing now, waiting its turn — its place told —, or planned. */
function State({ row, running }: { row: TaskRow; running: boolean }) {
  const { t } = useTranslation("task");
  const turn = row.planned?.turn;
  const look = running
    ? { icon: <Loader2Icon className="size-3.5 animate-spin" />, text: t("TaskQueue.state.RUNNING"), hint: t("TaskQueue.state.RUNNING.hint"), className: "bg-yes/15 text-yes" }
    : turn
      ? { icon: <PauseIcon className="size-3.5" />, text: t("TaskQueue.state.WAITING", { turn }), hint: t("TaskQueue.state.WAITING.hint"), className: "bg-maybe/15 text-maybe" }
      : { icon: <ClockIcon className="size-3.5" />, text: t("TaskQueue.state.PLANNED"), hint: t("TaskQueue.state.PLANNED.hint"), className: "bg-muted text-muted-foreground" };
  return (
    <span className={cn("inline-flex items-center gap-1 rounded-md px-1.5 py-0.5 text-xs font-medium", look.className)} title={look.hint}>
      {look.icon}
      {look.text}
    </span>
  );
}
