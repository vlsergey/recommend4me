/** A cell of the graph: its column — how far along the arrows it stands — and its row in that column. */
export type Cell = { layer: number; row: number };

/** An arrow drawn: from a kind to a kind, through the empty cells of the columns between them. */
export type Route = { from: string; to: string; cells: Cell[] };

/** The graph laid out on a grid: of the kinds leading to others or led to; the kinds of no arrow apart. */
export type GraphLayout = {
  layers: number;
  rows: number;
  placed: Map<string, Cell>;
  routes: Route[];
  alone: string[];
};

/**
 * The connected boxes, the arrows chosen for display and the boxes without arrows, shared by all layouts.
 */
export type GraphShape = { nodes: string[]; edges: (readonly [string, string])[]; alone: string[] };

/** The shape of the graph of [ids] and what each [leadsTo]. */
export function shapeOf(ids: readonly string[], leadsTo: Readonly<Record<string, readonly string[]>>, hideShortcuts: boolean): GraphShape {
  const edges = hideShortcuts ? reduced(leadsTo) : Object.entries(leadsTo).flatMap(([from, targets]) => targets.map((to) => [from, to] as const));
  const linked = new Set(edges.flat());
  return { nodes: ids.filter((k) => linked.has(k)), edges, alone: ids.filter((k) => !linked.has(k)) };
}

/** How many times the order of the columns is bettered, each way: enough for a graph of a few dozen kinds. */
const SWEEPS = 12;

/**
 * THE GRAPH OF THE KINDS OF THE WORKS ON A GRID, of its arrows alone — nothing measured, the screen's width none of it:
 * a kind's column is the longest way of arrows into it, moved up to the column before the nearest it leads to, an arrow over several columns goes through an empty cell of
 * each between, and the order of every column is bettered by the places of its neighbours (the mean of the rows of
 * what leads to it, then of what it leads to), the order of fewest crossings kept, each cell then put level with what
 * leads to it where it can. The arrows have no round
 * (TaskGraphTest).
 */
export function layOut({ nodes, edges, alone }: GraphShape): GraphLayout {
  const layer = layers(nodes, edges);
  // Of every column, its kinds and the empty cells arrows go through, in their order
  const columns: string[][] = [];
  const put = (id: string, at: number) => {
    columns[at] ??= [];
    columns[at].push(id);
  };
  for (const n of nodes) put(n, layer.get(n) ?? 0);
  // The steps of the arrows between neighbouring columns, and the way of every arrow
  const steps: [string, string][] = [];
  const ways: { from: string; to: string; ids: string[] }[] = [];
  for (const [from, to] of edges) {
    const ids = [from];
    for (let l = (layer.get(from) ?? 0) + 1; l < (layer.get(to) ?? 0); l++) {
      const id = `${from}>${to}@${l}`;
      put(id, l);
      ids.push(id);
    }
    ids.push(to);
    ways.push({ from, to, ids });
    for (let i = 1; i < ids.length; i++) steps.push([ids[i - 1], ids[i]]);
  }
  const order = bettered(columns, steps);
  const row = aligned(order, steps);
  const at = new Map<string, Cell>();
  order.forEach((column, l) => {
    for (const id of column) at.set(id, { layer: l, row: row.get(id) ?? 0 });
  });
  const placed = new Map(nodes.map((n) => [n, at.get(n) as Cell]));
  const routes = ways.map((w) => ({ from: w.from, to: w.to, cells: w.ids.map((id) => at.get(id) as Cell) }));
  return { layers: order.length, rows: Math.max(0, ...[...row.values()].map((r) => r + 1)), placed, routes, alone };
}

/**
 * The rows of the cells, column after column in their order: each at the mean row of what leads to it, if no cell of
 * its column above takes it — the arrows as straight as the order lets, a column's cells apart where they need to be.
 */
function aligned(order: string[][], steps: [string, string][]): Map<string, number> {
  const before = new Map<string, string[]>();
  for (const [a, b] of steps) before.set(b, [...(before.get(b) ?? []), a]);
  const row = new Map<string, number>();
  for (const column of order) {
    let last = -1;
    for (const id of column) {
      const near = (before.get(id) ?? []).map((n) => row.get(n)).filter((r): r is number => r !== undefined);
      const wish = near.length === 0 ? last + 1 : Math.round(near.reduce((s, r) => s + r, 0) / near.length);
      last = Math.max(last + 1, wish);
      row.set(id, last);
    }
  }
  return row;
}

/**
 * The arrows drawn: of what a kind leads to, those no longer way of arrows reaches too — the way shows it, and a graph of
 * every arrow is a web of lines over many columns.
 */
function reduced(leadsTo: Readonly<Record<string, readonly string[]>>): (readonly [string, string])[] {
  const reach = new Map<string, Set<string>>();
  const reached = (n: string): Set<string> => {
    const known = reach.get(n);
    if (known) return known;
    const out = new Set<string>();
    for (const to of leadsTo[n] ?? []) {
      out.add(to);
      for (const further of reached(to)) out.add(further);
    }
    reach.set(n, out);
    return out;
  };
  return Object.entries(leadsTo).flatMap(([from, to]) =>
    to.filter((t) => !to.some((other) => other !== t && reached(other).has(t))).map((t) => [from, t] as const),
  );
}

/** Of every kind, its column: the longest way of arrows into it, moved up to the column before what it leads to. */
function layers(nodes: string[], edges: (readonly [string, string])[]): Map<string, number> {
  const into = new Map<string, number>(nodes.map((n) => [n, 0]));
  const out = new Map<string, string[]>();
  for (const [from, to] of edges) {
    into.set(to, (into.get(to) ?? 0) + 1);
    out.set(from, [...(out.get(from) ?? []), to]);
  }
  const layer = new Map<string, number>();
  const ready = nodes.filter((n) => into.get(n) === 0);
  for (const n of ready) layer.set(n, 0);
  const sorted: string[] = [];
  while (ready.length > 0) {
    const n = ready.shift() as string;
    sorted.push(n);
    for (const to of out.get(n) ?? []) {
      layer.set(to, Math.max(layer.get(to) ?? 0, (layer.get(n) ?? 0) + 1));
      const left = (into.get(to) ?? 0) - 1;
      into.set(to, left);
      if (left === 0) ready.push(to);
    }
  }
  // Every kind leading to others moved up to the column before the nearest of them: no arrow longer than it must be
  for (const n of sorted.reverse()) {
    const next = (out.get(n) ?? []).map((to) => layer.get(to) ?? 0);
    if (next.length > 0) layer.set(n, Math.min(...next) - 1);
  }
  return layer;
}

/** The columns ordered by the mean rows of their neighbours, sweep after sweep, the order of fewest crossings kept. */
function bettered(columns: string[][], steps: [string, string][]): string[][] {
  const before = new Map<string, string[]>();
  const after = new Map<string, string[]>();
  for (const [a, b] of steps) {
    after.set(a, [...(after.get(a) ?? []), b]);
    before.set(b, [...(before.get(b) ?? []), a]);
  }
  const order = columns.map((c) => [...(c ?? [])]);
  let best = order.map((c) => [...c]);
  let fewest = crossings(order, steps);
  for (let sweep = 0; sweep < SWEEPS; sweep++) {
    const down = sweep % 2 === 0;
    const range = down ? order.map((_, i) => i).slice(1) : order.map((_, i) => i).slice(0, -1).reverse();
    for (const l of range) {
      const row = new Map<string, number>(order[down ? l - 1 : l + 1].map((id, i) => [id, i]));
      const of = down ? before : after;
      const mean = (id: string, i: number) => {
        const near = (of.get(id) ?? []).map((n) => row.get(n)).filter((r): r is number => r !== undefined);
        return near.length === 0 ? i : near.reduce((s, r) => s + r, 0) / near.length;
      };
      const keyed = order[l].map((id, i) => ({ id, key: mean(id, i) }));
      keyed.sort((a, b) => a.key - b.key);
      order[l] = keyed.map((k) => k.id);
    }
    const count = crossings(order, steps);
    if (count < fewest) {
      fewest = count;
      best = order.map((c) => [...c]);
    }
  }
  return best;
}

/** How many pairs of the steps between neighbouring columns cross. */
function crossings(order: string[][], steps: [string, string][]): number {
  const row = new Map<string, number>();
  const column = new Map<string, number>();
  order.forEach((ids, l) => {
    ids.forEach((id, i) => {
      row.set(id, i);
      column.set(id, l);
    });
  });
  let count = 0;
  for (let i = 0; i < steps.length; i++) {
    for (let j = i + 1; j < steps.length; j++) {
      const [a, b] = steps[i];
      const [c, d] = steps[j];
      const ra = row.get(a) ?? 0;
      const rc = row.get(c) ?? 0;
      if (column.get(a) === column.get(c) && (ra - rc) * ((row.get(b) ?? 0) - (row.get(d) ?? 0)) < 0) count++;
    }
  }
  return count;
}
