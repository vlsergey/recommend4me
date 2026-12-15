import { CheckIcon, ClockIcon, Loader2Icon, WorkflowIcon } from "lucide-react";
import type { CSSProperties, ReactNode } from "react";
import { useTranslation } from "react-i18next";
import type { QueuedTask } from "@/api/client";
import { RefreshSelect } from "@/components/RefreshSelect";
import { formatTime, formatTimeShort } from "@/i18n/format";
import { cn } from "@/lib/utils";
import { span, useTaskQueue, useTasksRefresh } from "./TaskQueue";
import graph from "./task-graph.json";
import { type Cell, layOut } from "./taskGraphLayout";

type Kind = QueuedTask["what"];

/** The height of a row of the graph and of a kind's box in it, pixels: what the arrows are drawn by. */
const ROW = 92;

/** Where an arrow leaves a box and comes into one, of the hundred units of a column: the box is 88 of them. */
const OUT = 94;
const IN = 6;

/** The graph of the kinds laid out: of the file the code made (TaskGraphTest), the same for every reading. */
const LAYOUT = layOut(graph.kinds, graph.leadsTo);

/** Of a kind, what its works in the queue say: one runs, some wait or are planned, or every one is done. */
type KindState = { state: "RUNNING" | "WAITING" | "DONE"; since?: string; currentAsOf?: string };

/**
 * THE KINDS OF THE COMPUTATIONS AND WHAT LEADS TO WHAT (owner, 2026-12-15): a box of every kind — its name, cut to the
 * box, whole in its hint; whether one of it runs, and how long, whether some wait, or every one is done; as of when its
 * values are current —, an arrow of every kind it may lead to, as the code makes them (TaskGraphTest). The boxes stand
 * still as the queue is read again, so a time of being current is seen growing; the kinds no arrow joins stand apart
 * below.
 */
export function TaskGraph() {
  const { t } = useTranslation("task");
  const [every, setEvery] = useTasksRefresh();
  const queue = useTaskQueue(every);
  const states = statesOf(queue.data?.works ?? []);
  const columns: CSSProperties = { gridTemplateColumns: `repeat(${LAYOUT.layers}, minmax(0, 1fr))` };
  return (
    <section className="flex flex-col gap-2 rounded-lg border bg-card p-4">
      <h2 className="flex items-center gap-2 font-semibold">
        <WorkflowIcon className="size-4" /> {t("TaskGraph.title")}
        <RefreshSelect every={every} onChange={setEvery} className="ml-auto" />
      </h2>
      <p className="text-xs text-muted-foreground">{t("TaskGraph.hint")}</p>
      <div className="relative" style={{ height: LAYOUT.rows * ROW }}>
        <svg
          aria-hidden
          className="absolute inset-0 size-full text-muted-foreground/50"
          viewBox={`0 0 ${LAYOUT.layers * 100} ${LAYOUT.rows * ROW}`}
          preserveAspectRatio="none"
        >
          {LAYOUT.routes.map((r) => (
            <g key={`${r.from}>${r.to}`}>
              <path d={wayOf(r.cells)} fill="none" stroke="currentColor" strokeWidth={1.25} vectorEffect="non-scaling-stroke" />
              <path d={headOf(r.cells[r.cells.length - 1])} fill="currentColor" />
            </g>
          ))}
        </svg>
        <div className="relative grid h-full" style={{ ...columns, gridTemplateRows: `repeat(${LAYOUT.rows}, ${ROW}px)` }}>
          {[...LAYOUT.placed].map(([kind, cell]) => (
            <KindBox key={kind} kind={kind as Kind} state={states.get(kind)} style={{ gridColumn: cell.layer + 1, gridRow: cell.row + 1 }} />
          ))}
        </div>
      </div>
      {LAYOUT.alone.length > 0 && (
        <>
          <h3 className="text-sm text-muted-foreground">{t("TaskGraph.alone")}</h3>
          <div className="grid" style={{ ...columns, gridAutoRows: `${ROW}px` }}>
            {LAYOUT.alone.map((kind) => (
              <KindBox key={kind} kind={kind as Kind} state={states.get(kind)} />
            ))}
          </div>
        </>
      )}
    </section>
  );
}

/** A kind's box: its name cut to the box, its state and as of when it is current — every word whole in its hint. */
function KindBox({ kind, state, style }: { kind: Kind; state?: KindState; style?: CSSProperties }) {
  const { t } = useTranslation("task");
  const name = t(`What.${kind}`);
  const s = state ?? { state: "DONE" };
  const look: Record<KindState["state"], { icon: ReactNode; text: string; className: string }> = {
    RUNNING: {
      icon: <Loader2Icon className="size-3 shrink-0 animate-spin" />,
      text: span(Date.now() - new Date(s.since ?? Date.now()).getTime(), t),
      className: "border-yes text-yes",
    },
    WAITING: { icon: <ClockIcon className="size-3 shrink-0" />, text: t("TaskGraph.waiting"), className: "border-maybe text-maybe" },
    // Done says nothing but its mark: its words, in the hint
    DONE: { icon: <CheckIcon className="size-3 shrink-0" />, text: "", className: "text-muted-foreground" },
  };
  const { icon, text, className } = look[s.state];
  const said = { RUNNING: t("TaskGraph.running", { span: text }), WAITING: text, DONE: t("TaskGraph.done") }[s.state];
  // Every kind it may start, the arrows a longer way gives too among them
  const leads = (graph.leadsTo as Record<string, string[]>)[kind] ?? [];
  const hint = [
    name,
    said,
    s.currentAsOf && t("TaskQueue.currentAsOf", { time: formatTime(s.currentAsOf) }),
    leads.length > 0 && t("TaskGraph.leadsTo", { kinds: leads.map((k) => t(`What.${k as Kind}`)).join(", ") }),
  ]
    .filter(Boolean)
    .join("\n");
  return (
    <div
      title={hint}
      style={style}
      className={cn(
        "flex h-20 w-[88%] flex-col justify-center self-center justify-self-center overflow-hidden rounded-md border bg-card px-1.5 text-xs",
        className,
      )}
    >
      <span className="line-clamp-2 font-medium break-words hyphens-auto text-foreground">{name}</span>
      <span className="flex min-w-0 items-center gap-1">
        {icon}
        <span className="truncate">{text}</span>
      </span>
      {s.currentAsOf && <span className="truncate text-muted-foreground tabular-nums">{formatTimeShort(s.currentAsOf)}</span>}
    </div>
  );
}

/**
 * Of every kind, its state by its works in the queue: running if one runs, waiting if one waits or is planned, else
 * done; current as of the earliest of its works' times.
 */
function statesOf(works: QueuedTask[]): Map<string, KindState> {
  const out = new Map<string, KindState>();
  const rank = { DONE: 0, WAITING: 1, RUNNING: 2 } as const;
  for (const w of works) {
    const state: KindState["state"] = w.state === "RUNNING" ? "RUNNING" : w.state === "FINISHED" ? "DONE" : "WAITING";
    const was = out.get(w.what) ?? { state: "DONE" };
    const asOf = [was.currentAsOf, w.currentAsOf ?? undefined].filter((a): a is string => !!a);
    out.set(w.what, {
      state: rank[state] > rank[was.state] ? state : was.state,
      since: state === "RUNNING" ? w.since : was.since,
      currentAsOf: asOf.sort((a, b) => new Date(a).getTime() - new Date(b).getTime())[0],
    });
  }
  return out;
}

/** The middle of a cell's height, in the units of the drawing: pixels. */
const middle = (c: Cell) => c.row * ROW + ROW / 2;

/** An arrow's way: out of the right of its first box, through the empty cells between, into the left of its last. */
function wayOf(cells: Cell[]): string {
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
function headOf(c: Cell): string {
  const x = c.layer * 100 + IN;
  const y = middle(c);
  return `M ${x - 5} ${y - 4} L ${x} ${y} L ${x - 5} ${y + 4} Z`;
}
