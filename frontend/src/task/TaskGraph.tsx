import { CheckIcon, ClockIcon, Loader2Icon, RotateCcwIcon, WorkflowIcon, XIcon } from "lucide-react";
import type { TFunction } from "i18next";
import type { CSSProperties } from "react";
import { useTranslation } from "react-i18next";
import type { Queue, TaskRow } from "@/api/client";
import { RefreshableSection } from "@/components/Refreshable";
import { typeIcon, typeTitle } from "@/contenttype/types";
import { formatTime, formatTimeShort, number } from "@/i18n/format";
import { sourceShort, sourceTitle } from "@/i18n/label";
import { cn } from "@/lib/utils";
import { currentAsOf, expectedOf, linesOf, type RunLine, rowsByKind, stateOf } from "./kindRuns";
import { span, TASKS_READING } from "./TaskQueue";
import graph from "./task-graph.json";
import { type Cell, layOut } from "./taskGraphLayout";

type Kind = TaskRow["what"];
type Translate = TFunction<"task">;

/**
 * The heights a box is made of, pixels — its frame, its name of two lines, a line of text — and the room between the
 * rows: a box's height is of its lines, known of the data, never measured, so the arrows are drawn by them.
 */
const FRAME = 14;
const NAME = 32;
const LINE = 16;
const GAP = 12;

/** Where an arrow leaves a box and comes into one, of the hundred units of a column: the box is 88 of them. */
const OUT = 94;
const IN = 6;
const BOX = 0.88;

/**
 * The room of a run's line besides its words, in characters of its text: the type's mark and the state's, the gaps
 * between its parts, the box's frame. A line's width is counted of its words, never measured.
 */
const LINE_ROOM = 7;

/** The graph of the kinds laid out: of the file the code made (TaskGraphTest), the same for every reading. */
const LAYOUT = layOut(graph.kinds, graph.leadsTo);

/** The height of a box of [lines] lines. */
const boxHeight = (lines: number) => FRAME + NAME + LINE * Math.max(1, lines);

/**
 * THE KINDS OF THE COMPUTATIONS AND WHAT LEADS TO WHAT (owner, 2026-12-15): a box of every kind — its name, cut to the
 * box, whole in its hint; of every content type it runs for, by the type's mark, and of every site of it where the sites
 * differ, whether one runs and how long, whether some wait, or all are done and how long the last run worked, and as of
 * when its values are current —, an arrow of every kind it may lead to, as the code makes them (TaskGraphTest). The
 * boxes stand in their columns and rows as the queue is read again, so a time of being current is seen growing; a box
 * is as high as its lines, its row as its highest. The kinds no arrow joins stand apart below.
 */
export function TaskGraph() {
  const { t } = useTranslation("task");
  return (
    <RefreshableSection
      id="tasks"
      read={TASKS_READING}
      title={
        <>
          <WorkflowIcon className="size-4" /> {t("TaskGraph.title")}
        </>
      }
      hint={t("TaskGraph.hint")}
    >
      {(queue) => <KindsGraph queue={queue.data} />}
    </RefreshableSection>
  );
}

/** The boxes of the kinds as the queue read tells them, and the arrows between them; the kinds of no arrow apart. */
function KindsGraph({ queue }: { queue?: Queue }) {
  const { t } = useTranslation("task");
  const rows = rowsByKind(queue?.rows ?? []);
  const lines = new Map(graph.kinds.map((k) => [k, linesOf(rows.get(k) ?? [], (r) => told(r, t))]));
  const heights = rowHeights(lines);
  const tops = heights.map((_, i) => heights.slice(0, i).reduce((s, h) => s + h, 0));
  const total = heights.reduce((s, h) => s + h, 0);
  const middle = (c: Cell) => tops[c.row] + heights[c.row] / 2;
  const columns: CSSProperties = { gridTemplateColumns: `repeat(${LAYOUT.layers}, minmax(0, 1fr))` };
  // Every column as wide as the longest line of any box needs, the graph scrolled sideways where the page is narrower
  const widest = Math.max(0, ...[...lines.values()].flat().map((l) => lineChars(l, t)));
  const width = `${Math.ceil((LAYOUT.layers * widest) / BOX)}ch`;
  return (
    <div className="overflow-x-auto">
      <div className="flex flex-col gap-2 text-xs" style={{ minWidth: width }}>
        <div className="relative" style={{ height: total }}>
          <svg aria-hidden className="absolute inset-0 size-full text-muted-foreground/50" viewBox={`0 0 ${LAYOUT.layers * 100} ${total}`} preserveAspectRatio="none">
            {LAYOUT.routes.map((r) => (
              <g key={`${r.from}>${r.to}`}>
                <path d={wayOf(r.cells, middle)} fill="none" stroke="currentColor" strokeWidth={1.25} vectorEffect="non-scaling-stroke" />
                <path d={headOf(r.cells[r.cells.length - 1], middle)} fill="currentColor" />
              </g>
            ))}
          </svg>
          <div className="relative grid h-full" style={{ ...columns, gridTemplateRows: heights.map((h) => `${h}px`).join(" ") }}>
            {[...LAYOUT.placed].map(([kind, cell]) => (
              <KindBox key={kind} kind={kind as Kind} lines={lines.get(kind) ?? []} style={{ gridColumn: cell.layer + 1, gridRow: cell.row + 1 }} />
            ))}
          </div>
        </div>
        {LAYOUT.alone.length > 0 && (
          <>
            <h3 className="text-sm text-muted-foreground">{t("TaskGraph.alone")}</h3>
            <div className="grid items-start" style={{ ...columns, rowGap: GAP }}>
              {LAYOUT.alone.map((kind) => (
                <KindBox key={kind} kind={kind as Kind} lines={lines.get(kind) ?? []} />
              ))}
            </div>
          </>
        )}
      </div>
    </div>
  );
}

/** The characters a run's line takes: the site's short name, the state's words, the time of being current, the marks. */
function lineChars(line: RunLine, t: Translate): number {
  const site = line.source ? sourceShort(line.source).length : 0;
  const current = currentAsOf(line.row);
  return site + textOf(line.row, t).length + (current ? formatTimeShort(current).length : 0) + LINE_ROOM;
}

/** Of every row of the graph, its height: of its highest box and the room after it. */
function rowHeights(lines: Map<string, RunLine[]>): number[] {
  const heights = Array.from({ length: LAYOUT.rows }, () => boxHeight(1) + GAP);
  for (const [kind, cell] of LAYOUT.placed) {
    heights[cell.row] = Math.max(heights[cell.row], boxHeight(linesCount(lines.get(kind) ?? [])) + GAP);
  }
  return heights;
}

/** The lines of text a box's runs take: one a run. */
function linesCount(lines: RunLine[]): number {
  return lines.length;
}

/** A kind's box: its name cut to two lines, a line of every run — every word whole in its hint. */
function KindBox({ kind, lines, style }: { kind: Kind; lines: RunLine[]; style?: CSSProperties }) {
  const { t } = useTranslation("task");
  const name = t(`What.${kind}`);
  const states = lines.map((l) => stateOf(l.row));
  const state = states.includes("RUNNING") ? "RUNNING" : states.includes("WAITING") ? "WAITING" : "DONE";
  // Every kind it may start, the arrows a longer way gives too among them
  const leads = (graph.leadsTo as Record<string, string[]>)[kind] ?? [];
  const hint = [
    name,
    ...lines.map((l) => hintOf(l, t)),
    leads.length > 0 && t("TaskGraph.leadsTo", { kinds: leads.map((k) => t(`What.${k as Kind}`)).join(", ") }),
  ]
    .filter(Boolean)
    .join("\n");
  return (
    <div
      title={hint}
      style={{ ...style, height: boxHeight(linesCount(lines)) }}
      className={cn(
        "flex w-[88%] flex-col self-center justify-self-center overflow-hidden rounded-md border bg-card px-1.5 py-1.5 leading-4",
        { RUNNING: "border-yes", WAITING: "border-maybe", DONE: "" }[state],
      )}
    >
      <span className="line-clamp-2 h-8 shrink-0 font-medium break-words hyphens-auto">{name}</span>
      {lines.length === 0 && <CheckIcon className="size-3 text-muted-foreground" />}
      {lines.map((l) => (
        <RunLines key={`${l.type}|${l.source}`} line={l} />
      ))}
    </div>
  );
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
  const current = currentAsOf(row);
  return (
    <span className="flex items-center gap-1 whitespace-nowrap tabular-nums">
      {TypeIcon && <TypeIcon className="size-3 shrink-0 text-muted-foreground" />}
      {line.source && <span className="text-muted-foreground">{sourceShort(line.source)}</span>}
      <span className={cn("flex items-center gap-1", look.className)}>
        {look.icon}
        {textOf(row, t)}
      </span>
      {current && <span className="ml-auto pl-1 text-muted-foreground">{formatTimeShort(current)}</span>}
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
  return `${stateOf(row)}|${textOf(row, t)}|${formatTimeShort(currentAsOf(row))}`;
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
  ]
    .filter(Boolean)
    .join(" ");
}

/** How long a row's last run worked, from its beginning to its end; nothing of none. */
function worked(row: TaskRow, t: Translate): string {
  return row.last ? span(new Date(row.last.ended).getTime() - new Date(row.last.began).getTime(), t) : "";
}

/** An arrow's way: out of the right of its first box, through the empty cells between, into the left of its last. */
function wayOf(cells: Cell[], middle: (c: Cell) => number): string {
  let x = cells[0].layer * 100 + OUT;
  let d = `M ${x} ${middle(cells[0])}`;
  cells.slice(1).forEach((c, i) => {
    const into = c.layer * 100 + IN;
    const mid = (x + into) / 2;
    d += ` C ${mid} ${middle(cells[i])} ${mid} ${middle(c)} ${into} ${middle(c)}`;
    x = into;
    // An empty cell is gone through to its other side
    if (i < cells.length - 2) {
      x = c.layer * 100 + OUT;
      d += ` L ${x} ${middle(c)}`;
    }
  });
  return d;
}

/** The head of an arrow, at the left of the box it comes into. */
function headOf(c: Cell, middle: (c: Cell) => number): string {
  const x = c.layer * 100 + IN;
  const y = middle(c);
  return `M ${x - 5} ${y - 4} L ${x} ${y} L ${x - 5} ${y + 4} Z`;
}
