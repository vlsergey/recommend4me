import { useQuery, useQueryClient } from "@tanstack/react-query";
import { CheckIcon, ClockIcon, ListOrderedIcon, Loader2Icon, PauseIcon, PlayIcon, RotateCcwIcon, XIcon, ZapIcon } from "lucide-react";
import { useEffect } from "react";
import { useTranslation } from "react-i18next";
import { api, unwrap, type QueuedTask, type Queue } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { RefreshSelect } from "@/components/RefreshSelect";
import { typeTitle } from "@/contenttype/types";
import { ago, duration, formatTime, number } from "@/i18n/format";
import { label, sourceTitle } from "@/i18n/label";
import { useRefresh } from "@/lib/useRefresh";
import { cn } from "@/lib/utils";

/** How often the queue is asked for again till the user chooses ([RefreshSelect]). */
const EVERY_MS = 2000;

/**
 * How often the queue of the computations is read again, as the user chose in its heading: the
 * background work in the header ([WorkProgress]), which has no heading of its own, reads as often.
 */
export function useTasksRefresh(): [number, (ms: number) => void] {
  return useRefresh("tasks.refresh", EVERY_MS);
}

/**
 * THE QUEUE OF THE COMPUTATIONS, as a timeline: the last works done with how long each took, the one
 * computing now with when it began and when it is expected to end, those waiting their turn and
 * those planned after the quiet that follows the changes that asked for them, with how long each is
 * expected to take — as long as the last run of its kind. Each with why: a grade changed, the user
 * answered on a tag, the pictures came… and how many times each.
 */
export function TaskQueue() {
  const { t } = useTranslation("task");
  const queryClient = useQueryClient();
  const [every, setEvery] = useTasksRefresh();
  const queue = useQuery({
    queryKey: ["tasks"],
    queryFn: async () => unwrap(await api.GET("/api/tasks")),
    refetchInterval: every || false,
  });
  const works = queue.data?.works ?? [];
  const paused = queue.data?.paused ?? false;
  // A work ended: the models it may have fitted read anew, not after their own long pause
  const lastEnded = works.filter((w) => w.state === "FINISHED").at(-1)?.ended;
  useEffect(() => {
    if (!lastEnded) return;
    void queryClient.invalidateQueries({ queryKey: ["models"] });
    void queryClient.invalidateQueries({ queryKey: ["model"] });
  }, [lastEnded, queryClient]);
  return (
    <section className="flex flex-col gap-2 rounded-lg border bg-card p-4">
      <h2 className="flex items-center gap-2 font-semibold">
        <ListOrderedIcon className="size-4" /> {t("TaskQueue.title")}
        {queue.data && <PauseButton paused={paused} className="ml-auto" />}
        <RefreshSelect every={every} onChange={setEvery} className={queue.data ? undefined : "ml-auto"} />
      </h2>
      <p className="text-xs text-muted-foreground">{t("TaskQueue.hint")}</p>
      {paused && (
        <p className="flex items-start gap-2 rounded-md bg-maybe/15 px-3 py-2 text-sm text-maybe">
          <PauseIcon className="mt-0.5 size-4 shrink-0" />
          {t("TaskQueue.paused")}
        </p>
      )}
      {queue.isError && <p className="text-sm text-destructive">{t("TaskQueue.loadError", { error: queue.error.message })}</p>}
      {queue.isSuccess && works.length === 0 && <p className="text-sm text-muted-foreground">{t("TaskQueue.empty")}</p>}
      {works.length > 0 && (
        <ul className="flex flex-col divide-y text-sm">
          {works.map((w, i) => (
            // biome-ignore lint/suspicious/noArrayIndexKey: a work of the queue has no id, and two alike in every field can stand in it: the place tells them apart
            <WorkRow key={`${w.state}:${w.what}:${w.type}:${w.source}:${w.facet}:${w.item}:${w.since}:${i}`} w={w} paused={paused} />
          ))}
        </ul>
      )}
    </section>
  );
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

/** A work: its state, what it does and of what, why, and its times — one not begun, after the pause. */
function WorkRow({ w, paused }: { w: QueuedTask; paused: boolean }) {
  const { t } = useTranslation("task");
  const of = [
    w.type && typeTitle(w.type),
    w.source && sourceTitle(w.source),
    w.facet && (w.labelKey ? label(w.labelKey) : w.facet),
    w.item && `#${w.item}`,
    w.works && t(`Works.${w.works}`),
    // A task over a scope of works goes over them a portion at a time; one of the works the user waits for, at once
    w.works && t("TaskQueue.inPortions"),
  ].filter(Boolean);
  // Of a task over the works, where it went: the place it goes on from, and of one done the place it left for the
  // run planned again — a sweep that never reaches the works it was planned for is seen by them
  const where = w.works ? places(w, t) : undefined;
  return (
    <li className={cn("flex flex-wrap items-baseline gap-x-3 gap-y-1 py-1.5", w.state === "FINISHED" && "opacity-70")}>
      <State w={w} />
      {w.priority && !w.works && (
        // Where it waits: the user's first, the background after; of a task over a scope of works its scope tells it
        <span
          className={cn("flex items-center gap-1 text-xs", w.priority === "asked" ? "text-foreground" : "text-muted-foreground")}
          title={t(`Priority.${w.priority}.hint`)}
        >
          {w.priority === "asked" && <ZapIcon className="size-3.5" />} {t(`Priority.${w.priority}`)}
        </span>
      )}
      <span className="font-medium">{t(`What.${w.what}`)}</span>
      {of.length > 0 && <span className="text-muted-foreground">{of.join(" · ")}</span>}
      {where && <span className="text-muted-foreground">{where}</span>}
      {w.reasons.length > 0 && (
        <span className="text-muted-foreground">
          {t("TaskQueue.because")} {w.reasons.map((r) => `${t(`Reason.${r.key}`)}${r.count > 1 ? ` ×${number(r.count)}` : ""}`).join(", ")}
        </span>
      )}
      <span className="ml-auto text-xs text-muted-foreground tabular-nums">
        <Times w={w} paused={paused} />
      </span>
    </li>
  );
}

/**
 * WHERE A TASK OVER THE WORKS WENT: the place it goes on from — the first work, or the work of the expected grade the
 * last run stopped after — and, of one done, where it stopped: at a place it left to the run planned again, or at the
 * end of the works it was to do. A run after run beginning and stopping at the same place is a sweep that never gets
 * to the works it was planned for (owner, 2026-12-10).
 */
function places(w: QueuedTask, t: PlaceWords): string {
  const from = place(w.fromGrade ?? undefined, w.fromWork ?? undefined, t);
  if (w.state !== "FINISHED") return t("TaskQueue.from", { from });
  const to = w.wentOn ? place(w.toGrade ?? undefined, w.toWork ?? undefined, t) : t("TaskQueue.theEnd", {});
  return t("TaskQueue.fromTo", { from, to });
}

/** A place of the works: the work and its expected grade; the first work of all when there is neither. */
function place(grade: number | undefined, work: string | undefined, t: PlaceWords): string {
  if (grade === undefined && work === undefined) return t("TaskQueue.theFirst", {});
  return t("TaskQueue.place", {
    work: work ? `#${work}` : "",
    grade: grade === undefined || !Number.isFinite(grade) ? t("TaskQueue.noGrade", {}) : number(grade),
  });
}

/** The words the places are told by. */
type PlaceWords = (
  key: "TaskQueue.from" | "TaskQueue.fromTo" | "TaskQueue.place" | "TaskQueue.theFirst" | "TaskQueue.theEnd" | "TaskQueue.noGrade",
  options: Record<string, unknown>,
) => string;

/**
 * The times of a work. Done: when it ended and how long it took. Running: when it began and when
 * it is expected to end. Waiting: since when, and how long it will take. Planned: when it is due —
 * one past due waits for the work before it — and how long it will take. Waiting or planned while
 * the works are paused: after the pause.
 */
function Times({ w, paused }: { w: QueuedTask; paused: boolean }) {
  const { t } = useTranslation("task");
  const since = new Date(w.since).getTime();
  // Left out comes as null at run time, whatever the type says
  const expectedMillis = w.expectedMillis ?? undefined;
  const expected = expectedMillis !== undefined ? t("TaskQueue.expected", { span: span(expectedMillis, t) }) : t("TaskQueue.noEstimate");
  switch (w.state) {
    case "FINISHED":
      // A work done says when it ended; without that, no span
      return t("TaskQueue.finished", { time: formatTime(w.ended), span: w.ended ? span(new Date(w.ended).getTime() - since, t) : "" });
    case "RUNNING": {
      // The step a work of several is at, and what it is of: "fitting the field Genre"
      const step = w.step ? [t(`Step.${w.step}`), w.stepOf && label(w.stepOf)].filter(Boolean).join(" ") : undefined;
      const began = [t("TaskQueue.began", { time: formatTime(w.since), span: span(Date.now() - since, t) }), step].filter(Boolean).join(" · ");
      // A work that tells how much of it is done: the share, and its end by the pace so far
      const done = w.progress ?? undefined;
      if (done !== undefined && done > 0) {
        const elapsed = Date.now() - since;
        const left = (elapsed * (1 - done)) / done;
        return `${began} · ${t("TaskQueue.progress", { percent: Math.floor(done * 100) })} · ${t("TaskQueue.endsIn", { span: span(left, t) })}`;
      }
      if (expectedMillis === undefined) return `${began} · ${t("TaskQueue.noEstimate")}`;
      const left = since + expectedMillis - Date.now();
      return `${began} · ${left > 0 ? t("TaskQueue.endsIn", { span: span(left, t) }) : t("TaskQueue.longer", { span: span(expectedMillis, t) })}`;
    }
    case "WAITING":
      return `${paused ? t("TaskQueue.afterPause") : t("TaskQueue.waiting", { when: ago(w.since) })} · ${expected}`;
    case "PLANNED": {
      const due = paused
        ? t("TaskQueue.afterPause")
        : w.due && new Date(w.due).getTime() > Date.now()
          ? t("TaskQueue.due", { when: ago(w.due) })
          : t("TaskQueue.overdue");
      return `${due} · ${expected}`;
    }
  }
}

/** A span to the second — "12 s", "3 min 05 s" — an hour or more as the coarse duration. */
function span(millis: number, t: (key: "Span.seconds" | "Span.minutesSeconds", options: Record<string, unknown>) => string): string {
  const seconds = Math.max(0, millis) / 1000;
  if (seconds < 60) return t("Span.seconds", { value: number(Number(seconds.toPrecision(seconds < 10 ? 2 : 3))) });
  if (seconds < 3600) return t("Span.minutesSeconds", { minutes: Math.floor(seconds / 60), seconds: String(Math.round(seconds % 60)).padStart(2, "0") });
  return duration(seconds);
}

/** The state of a work as a mark: done, failed or given up for newer data, computing now, waiting its turn, planned. */
function State({ w }: { w: QueuedTask }) {
  const { t } = useTranslation("task");
  const look = w.failed
    ? { icon: <XIcon className="size-3.5" />, text: t("TaskQueue.state.FAILED"), hint: t("TaskQueue.state.FAILED.hint"), className: "bg-destructive/15 text-destructive" }
    : w.givenUp
    ? { icon: <RotateCcwIcon className="size-3.5" />, text: t("TaskQueue.state.GIVEN_UP"), hint: t("TaskQueue.state.GIVEN_UP.hint"), className: "bg-muted text-muted-foreground" }
    : {
        FINISHED: { icon: <CheckIcon className="size-3.5" />, text: t("TaskQueue.state.FINISHED"), hint: t("TaskQueue.state.FINISHED.hint"), className: "bg-muted text-muted-foreground" },
        RUNNING: { icon: <Loader2Icon className="size-3.5 animate-spin" />, text: t("TaskQueue.state.RUNNING"), hint: t("TaskQueue.state.RUNNING.hint"), className: "bg-yes/15 text-yes" },
        WAITING: { icon: <PauseIcon className="size-3.5" />, text: t("TaskQueue.state.WAITING"), hint: t("TaskQueue.state.WAITING.hint"), className: "bg-maybe/15 text-maybe" },
        PLANNED: { icon: <ClockIcon className="size-3.5" />, text: t("TaskQueue.state.PLANNED"), hint: t("TaskQueue.state.PLANNED.hint"), className: "bg-muted text-muted-foreground" },
      }[w.state];
  return (
    <span className={cn("inline-flex items-center gap-1 rounded-md px-1.5 py-0.5 text-xs font-medium", look.className)} title={look.hint}>
      {look.icon}
      {look.text}
    </span>
  );
}
