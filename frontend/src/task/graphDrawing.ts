import type { ElkNode } from "elkjs/lib/elk-api";
import { type Cell, type GraphShape, layOut } from "./taskGraphLayout";

/**
 * THE WAYS THE GRAPH OF THE COMPUTATIONS IS LAID OUT, the user's choice (owner, 2026-12-16: "make several strategies
 * and let the user choose by a select box"), every one of them left to right: our own table — columns and rows of a
 * grid —, and the layered layouts of ELK (the Eclipse Layout Kernel) and of dagre, which place every box where its
 * arrows cross least and route the arrows between them.
 */
export const STRATEGIES = ["table", "elkAngles", "elkCurves", "dagre"] as const;
export type Strategy = (typeof STRATEGIES)[number];

/** The room between the boxes one above another, pixels. */
export const GAP = 12;

/** A box's width across, of the units of a drawing's width: a column of our table is a hundred of them. */
const BOX_UNITS = 88;

/** Where an arrow leaves a box of our table and comes into one, of the hundred units of a column. */
const OUT = 94;
const IN = 6;

/** The room between the columns of the layered layouts, of the units across. */
const BETWEEN_LAYERS = 36;

/**
 * A graph drawn: every box's place — across of the units of [width], the page spreading them over its width; down
 * of pixels, a box as high as its lines — and every arrow as a path of the same units, its head apart.
 */
export type Drawing = {
  width: number;
  height: number;
  boxes: Map<string, { x: number; y: number; w: number; h: number }>;
  arrows: { key: string; way: string; head: string }[];
};

/** A box's height, pixels, of its id: the strategies lay the boxes out by what they are, nothing measured. */
type Heights = (id: string) => number;

/** The graph of [shape] drawn by [strategy]: at once by our table, later by a library, loaded once it is chosen. */
export function drawn(strategy: Strategy, shape: GraphShape, height: Heights): Drawing | Promise<Drawing> {
  switch (strategy) {
    case "table":
      return tableDrawn(shape, height);
    case "elkAngles":
      return elkDrawn(shape, height, "ORTHOGONAL");
    case "elkCurves":
      return elkDrawn(shape, height, "SPLINES");
    case "dagre":
      return dagreDrawn(shape, height);
  }
}

/**
 * Our own table (`layOut`): a kind's column by the way of arrows into it, its row by its neighbours; a row as high as
 * its highest box, the boxes in their cells' middle, an arrow curving from a box's right to the next one's left.
 */
function tableDrawn(shape: GraphShape, height: Heights): Drawing {
  const layout = layOut(shape);
  const rows = Array.from({ length: layout.rows }, () => GAP);
  for (const [id, cell] of layout.placed) rows[cell.row] = Math.max(rows[cell.row], height(id) + GAP);
  const tops = rows.map((_, i) => rows.slice(0, i).reduce((s, h) => s + h, 0));
  const middle = (c: Cell) => tops[c.row] + rows[c.row] / 2;
  const boxes = new Map(
    [...layout.placed].map(([id, c]) => [id, { x: c.layer * 100 + IN, y: middle(c) - height(id) / 2, w: BOX_UNITS, h: height(id) }]),
  );
  const arrows = layout.routes.map((r) => {
    const end = r.cells[r.cells.length - 1];
    return { key: `${r.from}>${r.to}`, way: tableWay(r.cells, middle), head: headAt(end.layer * 100 + IN, middle(end)) };
  });
  return { width: layout.layers * 100, height: rows.reduce((s, h) => s + h, 0), boxes, arrows };
}

/** The way of an arrow of our table through its [cells]: a curve from column to column, straight through an empty cell. */
function tableWay(cells: Cell[], middle: (c: Cell) => number): string {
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

/** The head of an arrow coming from the left into a box at [x], [y]. */
function headAt(x: number, y: number): string {
  return `M ${x - 5} ${y - 4} L ${x} ${y} L ${x - 5} ${y + 4} Z`;
}

type Point = { x: number; y: number };

/**
 * ELK's layered layout, left to right — its columns by the arrows, the order in them of fewest crossings, the boxes
 * placed so the arrows run straight —, the arrows by [routing]: at right angles, the arrows of one box sharing their
 * way, or as curves.
 */
async function elkDrawn(shape: GraphShape, height: Heights, routing: "ORTHOGONAL" | "SPLINES"): Promise<Drawing> {
  const { default: ELK } = await import("elkjs/lib/elk.bundled.js");
  const graph: ElkNode = {
    id: "graph",
    layoutOptions: {
      "elk.algorithm": "layered",
      "elk.direction": "RIGHT",
      "elk.edgeRouting": routing,
      "elk.layered.mergeEdges": String(routing === "ORTHOGONAL"),
      "elk.spacing.nodeNode": String(GAP),
      "elk.layered.spacing.nodeNodeBetweenLayers": String(BETWEEN_LAYERS),
      "elk.spacing.edgeNode": "6",
      "elk.spacing.edgeEdge": "4",
      "elk.layered.spacing.edgeNodeBetweenLayers": "6",
      "elk.layered.spacing.edgeEdgeBetweenLayers": "4",
      "elk.padding": "[top=0,left=0,bottom=0,right=0]",
    },
    children: shape.nodes.map((id) => ({ id, width: BOX_UNITS, height: height(id) })),
    edges: shape.edges.map(([from, to]) => ({ id: `${from}>${to}`, sources: [from], targets: [to] })),
  };
  const laid = await new ELK().layout(graph);
  const boxes = new Map((laid.children ?? []).map((c) => [c.id, { x: c.x ?? 0, y: c.y ?? 0, w: c.width ?? 0, h: c.height ?? 0 }]));
  const arrows = (laid.edges ?? []).flatMap((e) =>
    (e.sections ?? []).map((s, i) => ({
      key: `${e.id}#${i}`,
      way: routing === "SPLINES" ? splineThrough(s.startPoint, s.bendPoints ?? [], s.endPoint) : lineThrough([s.startPoint, ...(s.bendPoints ?? []), s.endPoint]),
      head: headAt(s.endPoint.x, s.endPoint.y),
    })),
  );
  return { width: laid.width ?? 0, height: laid.height ?? 0, boxes, arrows };
}

/** Straight lines through [points]. */
function lineThrough(points: Point[]): string {
  return points.map((p, i) => `${i === 0 ? "M" : "L"} ${p.x} ${p.y}`).join(" ");
}

/** ELK's spline: its bend points the control points of cubic curves, three by three; what is left, a shorter curve. */
function splineThrough(start: Point, bends: Point[], end: Point): string {
  const points = [...bends, end];
  let d = `M ${start.x} ${start.y}`;
  let i = 0;
  for (; i + 2 < points.length; i += 3) d += ` C ${points[i].x} ${points[i].y} ${points[i + 1].x} ${points[i + 1].y} ${points[i + 2].x} ${points[i + 2].y}`;
  const left = points.slice(i);
  if (left.length === 2) d += ` Q ${left[0].x} ${left[0].y} ${left[1].x} ${left[1].y}`;
  if (left.length === 1) d += ` L ${left[0].x} ${left[0].y}`;
  return d;
}

/** dagre's layered layout, left to right, each arrow a smooth curve through the points it gives between its boxes. */
async function dagreDrawn(shape: GraphShape, height: Heights): Promise<Drawing> {
  const dagre = await import("@dagrejs/dagre");
  const g = new dagre.graphlib.Graph();
  g.setGraph({ rankdir: "LR", nodesep: GAP, ranksep: BETWEEN_LAYERS, edgesep: 4, marginx: 0, marginy: 0 });
  g.setDefaultEdgeLabel(() => ({}));
  for (const id of shape.nodes) g.setNode(id, { width: BOX_UNITS, height: height(id) });
  for (const [from, to] of shape.edges) g.setEdge(from, to);
  dagre.layout(g);
  const boxes = new Map(
    shape.nodes.map((id) => {
      const n = g.node(id);
      return [id, { x: n.x - n.width / 2, y: n.y - n.height / 2, w: n.width, h: n.height }];
    }),
  );
  // An arrow leaves a box at its right and comes into one at its left, as in every other layout: dagre's ends are where
  // its line meets a box's frame, the top or the bottom as well
  const arrows = shape.edges.map(([from, to]) => {
    const a = g.node(from);
    const b = g.node(to);
    const end = { x: b.x - b.width / 2, y: b.y };
    const points = [{ x: a.x + a.width / 2, y: a.y }, ...g.edge(from, to).points.slice(1, -1), end];
    return { key: `${from}>${to}`, way: smoothThrough(points), head: headAt(end.x, end.y) };
  });
  const { width = 0, height: total = 0 } = g.graph();
  return { width, height: total, boxes, arrows };
}

/** A smooth curve through [points]: from the first to the last, bent towards each between. */
function smoothThrough(points: Point[]): string {
  let d = `M ${points[0].x} ${points[0].y}`;
  for (let i = 1; i < points.length - 1; i++) {
    const p = points[i];
    const next = points[i + 1];
    d += ` Q ${p.x} ${p.y} ${(p.x + next.x) / 2} ${(p.y + next.y) / 2}`;
  }
  const last = points[points.length - 1];
  return `${d} L ${last.x} ${last.y}`;
}
