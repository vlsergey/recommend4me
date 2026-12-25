import { CheckIcon, ClockIcon, EyeIcon, EyeOffIcon, Loader2Icon, RotateCcwIcon, WorkflowIcon, XIcon } from "lucide-react";
import type { TFunction } from "i18next";
import { type CSSProperties, useLayoutEffect, useMemo, useState } from "react";
import { useTranslation } from "react-i18next";
import type { Queue, TaskRow } from "@/api/client";
import { RefreshableSection } from "@/components/Refreshable";
import { typeIcon, typeTitle } from "@/contenttype/types";
import { formatTime, formatTimeShort, number } from "@/i18n/format";
import { sourceShort, sourceTitle } from "@/i18n/label";
import { usePref } from "@/lib/usePref";
import { cn } from "@/lib/utils";
import { currentAsOf, expectedOf, linesOf, type RunLine, rowsByKind, scoreBoundary, stateOf } from "./kindRuns";
import { span, TASKS_READING } from "./TaskQueue";
import { graph } from "./task-graph";
import { type Drawing, drawn, GAP, STRATEGIES, type Strategy } from "./graphDrawing";
import { type GraphShape, shapeOf } from "./taskGraphLayout";
import { useBoxMoves } from "./useBoxMoves";

type Kind = TaskRow["what"];
type EventName = (typeof graph.events)[number];
type Translate = TFunction<"task">;

/**
 * The heights a box is made of, pixels — its frame, its name of two lines, a line of text: a box's height is of its
 * lines, known of the data, never measured, so the arrows are drawn by them.
 */
const FRAME = 14;
const NAME = 32;
const LINE = 16;

/** A box's share of the width of a column of our table: a box is as wide as its longest line, the column wider. */
const BOX = 0.88;

/**
 * The room of a run's line besides its words, in characters of its text: the type's mark and the state's, the gaps
 * between its parts, the box's frame. A line's width is counted of its words, never measured.
 */
const LINE_ROOM = 7;

/** The room of a box's name, in characters: a box is no narrower, whatever its lines. */
const NAME_ROOM = 22;

const EVENTS = new Set<string>(graph.events);
const FLOW = graph.flow as Readonly<Record<string, readonly string[]>>;

/**
 * The graph with the events but the [hidden] ones: an arrow into a hidden event goes on to where that event leads,
 * through every hidden one after it.
 */
function withEventsBut(hidden: ReadonlySet<string>, hideShortcuts: boolean): GraphShape {
  if (hidden.size === 0) return shapeOf([...graph.kinds, ...graph.events], graph.flow, hideShortcuts);
  const shown = [...graph.kinds, ...graph.events.filter((e) => !hidden.has(e))];
  const after = (id: string, seen: Set<string>): string[] =>
    (FLOW[id] ?? []).flatMap((n) => {
      if (!hidden.has(n)) return [n];
      if (seen.has(n)) return [];
      seen.add(n);
      return after(n, seen);
    });
  const links = Object.fromEntries(shown.map((id) => [id, [...new Set(after(id, new Set()))]]));
  return shapeOf(shown, links, hideShortcuts);
}

/** The height of a box of [lines] lines; of its name alone, with no statistics shown or of an event. */
const boxHeight = (lines: number | undefined) => FRAME + NAME + (lines === undefined ? 0 : LINE * Math.max(1, lines));

/**
 * THE KINDS OF THE COMPUTATIONS AND WHAT LEADS TO WHAT (owner, 2026-12-15): a box of every kind — its name, cut to the
 * box, whole in its hint; of every content type it runs for, by the type's mark, and of every site of it where the sites
 * differ, whether one runs and how long, whether some wait, or all are done and how long the last run worked, and as of
 * when its values are current —, an arrow of every kind it may lead to, as the code makes them (TaskGraphTest), laid
 * out the way the user chose (`graphDrawing.ts`). The boxes stand where they are as the queue is read again, so a time
 * of being current is seen growing; a box is as high as its lines. The kinds no arrow joins stand apart below.
 */
export function TaskGraph() {
  const { t } = useTranslation("task");
  const [stats, setStats] = usePref("tasks.graph.stats", true);
  const [events, setEvents] = usePref("tasks.graph.events", false);
  const [hideShortcuts, setHideShortcuts] = usePref("tasks.graph.hideShortcuts", false);
  const [strategyKept, setStrategy] = usePref<string>("tasks.graph.layout", "table");
  const strategy = STRATEGIES.find((s) => s === strategyKept) ?? "table";
  // The events the user hid, of those the graph still has
  const [hiddenKept, setHidden] = usePref<string[]>("tasks.graph.hiddenEvents", []);
  const hidden = graph.events.filter((e) => hiddenKept.includes(e));
  const hiddenKey = hidden.join(",");
  // biome-ignore lint/correctness/useExhaustiveDependencies: [hiddenKey] names the events hidden, [hidden] a new array every drawing
  const shape = useMemo(
    () => (events ? withEventsBut(new Set(hidden), hideShortcuts) : shapeOf(graph.kinds, graph.leadsTo, hideShortcuts)),
    [events, hiddenKey, hideShortcuts],
  );
  const hide = (event: string) => setHidden([...hidden, event]);
  return (
    <RefreshableSection
      id="tasks"
      read={TASKS_READING}
      title={
        <>
          <WorkflowIcon className="size-4" /> {t("TaskGraph.title")}
        </>
      }
      actions={() => (
        <span className="flex flex-wrap items-center gap-3 text-xs font-normal">
          <label className="flex items-center gap-1" title={t("TaskGraph.layout.hint")}>
            {t("TaskGraph.layout")}
            <select
              value={strategy}
              onChange={(e) => setStrategy(e.currentTarget.value)}
              className="h-7 rounded-md border bg-background px-1.5 text-foreground"
            >
              {STRATEGIES.map((s) => (
                <option key={s} value={s}>
                  {t(`TaskGraph.layout.${s}`)}
                </option>
              ))}
            </select>
          </label>
          <Toggle on={stats} set={setStats} word={t("TaskGraph.stats")} hint={t("TaskGraph.stats.hint")} />
          <Toggle on={events} set={setEvents} word={t("TaskGraph.events")} hint={t("TaskGraph.events.hint")} />
          <Toggle on={hideShortcuts} set={setHideShortcuts} word={t("TaskGraph.hideShortcuts")} hint={t("TaskGraph.hideShortcuts.hint")} />
          {events && hidden.length > 0 && (
            <button
              type="button"
              onClick={() => setHidden([])}
              title={t("TaskGraph.unhide.hint")}
              className="flex items-center gap-1 text-muted-foreground hover:text-foreground"
            >
              <EyeIcon className="size-3.5" /> {t("TaskGraph.unhide", { count: hidden.length })}
            </button>
          )}
        </span>
      )}
      hint={t("TaskGraph.hint")}
    >
      {(queue) => <KindsGraph queue={queue.data} stats={stats} shape={shape} strategy={strategy} hide={hide} />}
    </RefreshableSection>
  );
}

/** A switch of what the graph shows, kept in the browser. */
function Toggle({ on, set, word, hint }: { on: boolean; set: (on: boolean) => void; word: string; hint: string }) {
  return (
    <label className="flex items-center gap-1" title={hint}>
      <input type="checkbox" checked={on} onChange={() => set(!on)} className="size-3.5" />
      {word}
    </label>
  );
}

/**
 * The boxes of the kinds as the queue read tells them — their lines of the rows, with [stats] — and the arrows between
 * them of [shape], laid out by [strategy], with the events it holds between them as boxes of their own, each of which the
 * user may [hide]; the boxes of no arrow apart. A drawing a library makes comes later: the one before stands till then,
 * and the boxes move from it to their new places (`useBoxMoves`), as they do whenever what is drawn changes.
 */
function KindsGraph({ queue, stats, shape, strategy, hide }: { queue?: Queue; stats: boolean; shape: GraphShape; strategy: Strategy; hide: (event: string) => void }) {
  const { t } = useTranslation("task");
  const rows = rowsByKind(queue?.rows ?? []);
  const lines = new Map<string, RunLine[] | undefined>(graph.kinds.map((k) => [k, stats ? linesOf(rows.get(k) ?? [], (r) => told(r, t)) : undefined]));
  const height = (id: string) => boxHeight(lines.get(id)?.length);
  // Hiding direct arrows changes the drawing even when every box stays the same.
  const key = `${strategy}|${shape.nodes.map((id) => `${id}:${height(id)}`).join(",")}|${shape.edges.join("|")}`;
  const [shown, setShown] = useState<{ key: string; drawing: Drawing; failed?: string }>();
  const moves = useBoxMoves(shown?.key ?? "");
  // biome-ignore lint/correctness/useExhaustiveDependencies: [key] names everything the drawing is made of
  useLayoutEffect(() => {
    let live = true;
    const show = (drawing: Drawing, failed?: string) => {
      if (!live) return;
      if (shown !== undefined) moves.remember();
      setShown({ key, drawing, failed });
    };
    const made = drawn(strategy, shape, height);
    if (made instanceof Promise) made.then(show, (e: unknown) => show(drawn("table", shape, height) as Drawing, String(e)));
    else show(made);
    return () => {
      live = false;
    };
  }, [key]);
  if (shown === undefined) return null;
  const { drawing } = shown;
  // A box as wide as the longest line of any box needs, the graph scrolled sideways where the window is narrower
  const widest = Math.max(NAME_ROOM, ...[...lines.values()].flatMap((l) => l ?? []).map((l) => lineChars(l, t)));
  const width = `${Math.ceil((drawing.width * widest) / (BOX * 100))}ch`;
  const across = (units: number) => `${(units / drawing.width) * 100}%`;
  const placed = (id: string): CSSProperties | undefined => {
    const b = drawing.boxes.get(id);
    return b && { position: "absolute", left: across(b.x), width: across(b.w), top: b.y };
  };
  return (
    <div className="overflow-x-auto">
      {shown.failed && <p className="text-xs text-destructive">{t("TaskGraph.layout.failed", { error: shown.failed })}</p>}
      <div className="flex flex-col gap-2 text-xs" style={{ minWidth: width }}>
        <div className="relative" style={{ height: drawing.height }}>
          <svg
            aria-hidden
            className={cn("absolute inset-0 size-full text-muted-foreground/50 transition-opacity duration-300", moves.moving && "opacity-0 duration-0")}
            viewBox={`0 0 ${drawing.width} ${drawing.height}`}
            preserveAspectRatio="none"
          >
            {drawing.arrows.map((a) => (
              <g key={a.key}>
                <path d={a.way} fill="none" stroke="currentColor" strokeWidth={1.25} vectorEffect="non-scaling-stroke" />
                <path d={a.head} fill="currentColor" />
              </g>
            ))}
          </svg>
          {shape.nodes
            .filter((id) => drawing.boxes.has(id))
            .map((id) =>
              EVENTS.has(id) ? (
                <EventBox key={id} event={id as EventName} hide={() => hide(id)} place={moves.boxRef(id)} style={placed(id)} />
              ) : (
                <KindBox key={id} kind={id as Kind} lines={lines.get(id)} place={moves.boxRef(id)} style={placed(id)} />
              ),
            )}
        </div>
        {shape.alone.length > 0 && (
          <>
            <h3 className="text-sm text-muted-foreground">{t("TaskGraph.alone")}</h3>
            <div className="grid items-start" style={{ gridTemplateColumns: `repeat(auto-fill, minmax(${Math.ceil(widest / BOX)}ch, 1fr))`, rowGap: GAP }}>
              {shape.alone.map((id) =>
                EVENTS.has(id) ? (
                  <EventBox key={id} event={id as EventName} hide={() => hide(id)} place={moves.boxRef(id)} />
                ) : (
                  <KindBox key={id} kind={id as Kind} lines={lines.get(id)} place={moves.boxRef(id)} />
                ),
              )}
            </div>
          </>
        )}
      </div>
    </div>
  );
}

function position(row: TaskRow): string {
  return scoreBoundary(row) ?? formatTimeShort(currentAsOf(row));
}

/** The characters a run's line takes: the site's short name, the state's words, the position, the marks. */
function lineChars(line: RunLine, t: Translate): number {
  const site = line.source ? sourceShort(line.source).length : 0;
  return site + textOf(line.row, t).length + position(line.row).length + LINE_ROOM;
}

/** A kind's box: its name cut to two lines, a line of every run, if shown — every word whole in its hint. */
function KindBox({ kind, lines, place, style }: { kind: Kind; lines?: RunLine[]; place: (e: HTMLElement | null) => void; style?: CSSProperties }) {
  const { t } = useTranslation("task");
  const { t: named } = useTranslation("background-tasks");
  const name = named(kind);
  const states = (lines ?? []).map((l) => stateOf(l.row));
  const state = states.includes("RUNNING") ? "RUNNING" : states.includes("WAITING") ? "WAITING" : "DONE";
  // Every kind it may start, the arrows a longer way gives too among them
  const leads = (graph.leadsTo as Readonly<Record<string, readonly string[]>>)[kind] ?? [];
  const hint = [
    name,
    ...(lines ?? []).map((l) => hintOf(l, t)),
    leads.length > 0 && t("TaskGraph.leadsTo", { kinds: leads.map((k) => named(k as Kind)).join(", ") }),
  ]
    .filter(Boolean)
    .join("\n");
  return (
    <div
      ref={place}
      title={hint}
      style={{ ...style, height: boxHeight(lines?.length) }}
      className={cn(
        "flex w-[88%] flex-col self-center justify-self-center overflow-hidden rounded-md border bg-card px-1.5 py-1.5 leading-4",
        { RUNNING: "border-yes", WAITING: "border-maybe", DONE: "" }[state],
      )}
    >
      <span className="line-clamp-2 h-8 shrink-0 font-medium break-words hyphens-auto">{name}</span>
      {lines?.length === 0 && <CheckIcon className="size-3 text-muted-foreground" />}
      {lines?.map((l) => (
        <RunLines key={`${l.type}|${l.source}`} line={l} />
      ))}
    </div>
  );
}

/**
 * An event's box, told apart from the kinds' (owner, 2026-12-16): round, its frame dashed, its name slanted; the kinds
 * it leads to, through other events, in its hint; a button to [hide] it from the graph, the arrows through it going on
 * straight.
 */
function EventBox({ event, hide, place, style }: { event: EventName; hide: () => void; place: (e: HTMLElement | null) => void; style?: CSSProperties }) {
  const { t } = useTranslation("task");
  const { t: named } = useTranslation("background-tasks");
  const { t: told } = useTranslation("events");
  const leads = kindsAfter(event);
  const hint = [
    told(event),
    t("TaskGraph.event", { name: event }),
    leads.length > 0 && t("TaskGraph.leadsTo", { kinds: leads.map((k) => named(k as Kind)).join(", ") }),
  ]
    .filter(Boolean)
    .join("\n");
  return (
    <div
      ref={place}
      title={hint}
      style={{ ...style, height: boxHeight(undefined) }}
      className="flex w-[88%] items-center gap-1 self-center justify-self-center overflow-hidden rounded-full border border-dashed border-muted-foreground/60 bg-muted/40 py-1.5 pr-2 pl-3 leading-4 text-muted-foreground italic"
    >
      <span className="line-clamp-2 min-w-0 flex-1 break-words hyphens-auto">{told(event)}</span>
      <button type="button" onClick={hide} title={t("TaskGraph.hide")} className="shrink-0 rounded-full p-0.5 hover:bg-muted hover:text-foreground">
        <EyeOffIcon className="size-3.5" />
      </button>
    </div>
  );
}

/** The kinds an event leads to, through other events. */
function kindsAfter(event: string): string[] {
  const flow = graph.flow as Readonly<Record<string, readonly string[]>>;
  const kinds = new Set<string>();
  const seen = new Set<string>();
  const next = [...(flow[event] ?? [])];
  while (next.length > 0) {
    const n = next.shift() as string;
    if (seen.has(n)) continue;
    seen.add(n);
    if (EVENTS.has(n)) next.push(...(flow[n] ?? []));
    else kinds.add(n);
  }
  return [...kinds].sort();
}

/** The line of a run: the type's mark, the site's short name where told, the state and its time, the time of being current. */
function RunLines({ line }: { line: RunLine }) {
  const { t } = useTranslation("task");
  const TypeIcon = line.type ? typeIcon(line.type) : undefined;
  const { row } = line;
  const outcome = row.last?.outcome;
  const look = {
    RUNNING: { icon: <Loader2Icon className="size-3 shrink-0 animate-spin" />, className: "text-yes" },
    WAITING: { icon: <ClockIcon className="size-3 shrink-0" />, className: "text-maybe" },
    DONE: {
      icon:
        outcome === "failed" ? (
          <XIcon className="size-3 shrink-0 text-destructive" />
        ) : outcome === "givenUp" ? (
          <RotateCcwIcon className="size-3 shrink-0" />
        ) : (
          <CheckIcon className="size-3 shrink-0" />
        ),
      className: "text-muted-foreground",
    },
  }[stateOf(row)];
  const current = position(row);
  return (
    <span className="flex items-center gap-1 whitespace-nowrap tabular-nums">
      {TypeIcon && <TypeIcon className="size-3 shrink-0 text-muted-foreground" />}
      {line.source && <span className="text-muted-foreground">{sourceShort(line.source)}</span>}
      <span className={cn("flex items-center gap-1", look.className)}>
        {look.icon}
        {textOf(row, t)}
      </span>
      {current && <span className="ml-auto pl-1 text-muted-foreground">{current}</span>}
    </span>
  );
}

/** The short word of a row's state: how long it runs, its turn or that it waits, how long its last run worked. */
function textOf(row: TaskRow, t: Translate): string {
  if (row.running) return span(Date.now() - new Date(row.running.since).getTime(), t);
  if (row.planned) return row.planned.turn ? t("TaskGraph.turn", { turn: row.planned.turn }) : t("TaskGraph.waiting");
  return worked(row, t);
}

/** All a box shows of a row, as one text: what tells the sites of a type alike or apart. */
function told(row: TaskRow, t: Translate): string {
  return `${stateOf(row)}|${textOf(row, t)}|${position(row)}`;
}

/**
 * A row of the hint: of which type and site, its state, its last run and what it made, how long its runs took and
 * usually take, as of when it is current.
 */
function hintOf(line: RunLine, t: Translate): string {
  const { row } = line;
  const of = [line.type && typeTitle(line.type), line.source && sourceTitle(line.source)].filter(Boolean).join(" · ");
  const state = {
    RUNNING: t("TaskGraph.running", { span: textOf(row, t) }),
    WAITING: textOf(row, t),
    DONE: t("TaskGraph.done"),
  }[stateOf(row)];
  const last = row.last && t(`TaskGraph.lastRun.${row.last.outcome}`, { span: worked(row, t), time: formatTime(row.last.ended) });
  const where = row.last && row.inPortions && t(row.last.wentOn ? "TaskQueue.wentOn" : "TaskQueue.toTheEnd");
  const results = row.last?.results.map((r) => t(`Result.${r.key}`, { value: number(r.value) })).join(", ");
  const expected = expectedOf(row);
  const usually = expected !== undefined && t("TaskGraph.usually", { span: span(expected, t), spans: row.durations.map((d) => span(d, t)).join(", ") });
  const current = currentAsOf(row);
  return [
    of && `${of}:`,
    [state, last, where, results].filter(Boolean).join("; "),
    usually && `(${usually})`,
    current && t("TaskQueue.currentAsOf", { time: formatTime(current) }),
    scoreBoundary(row),
  ]
    .filter(Boolean)
    .join(" ");
}

/** How long a row's last run worked, from its beginning to its end; nothing of none. */
function worked(row: TaskRow, t: Translate): string {
  return row.last ? span(new Date(row.last.ended).getTime() - new Date(row.last.began).getTime(), t) : "";
}
