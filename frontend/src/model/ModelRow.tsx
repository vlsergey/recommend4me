import type { ReactNode } from "react";
import { ChevronDownIcon, Loader2Icon } from "lucide-react";
import { useTranslation } from "react-i18next";
import type { ModelState } from "@/api/client";
import { formatDate } from "@/i18n/format";
import { usePref } from "@/lib/usePref";
import { cn } from "@/lib/utils";
import { QualityShown } from "./modelQuality";
import { settingsText, took, TriedSettings } from "./TriedSettings";

/** Where a model stands: being fitted, fitted before what it learns from changed, never fitted, or fitted on all of it. */
export type ModelStatus = "running" | "stale" | "notFitted" | "fresh";

export function statusOf(m: ModelState): ModelStatus {
  if (m.running) return "running";
  if (m.fittedAt === undefined) return "notFitted";
  return m.stale ? "stale" : "fresh";
}

/** The mark of a model's status: a spinner while it is fitted, a dot of its colour else. */
export function StatusMark({ status }: { status: ModelStatus }) {
  const { t } = useTranslation("model");
  if (status === "running") return <Loader2Icon className="size-3.5 shrink-0 animate-spin text-muted-foreground" aria-label={t("ModelsScreen.status.running")} />;
  return (
    <span
      className={cn("inline-block size-2.5 shrink-0 rounded-full", status === "fresh" ? "bg-yes" : status === "stale" ? "bg-maybe" : "bg-muted-foreground/40")}
      title={t(`ModelsScreen.status.${status}`)}
    />
  );
}

/**
 * THE CHOICE OF A MODEL'S METHOD, alike for every model: a list of its methods when it has more than one, the one it
 * learns with as words when it has one alone.
 */
export function MethodChoice({
  label,
  hint,
  value,
  options,
  busy,
  onChange,
  bare = false,
}: {
  /** Said beside the list; of a [bare] one, only to a screen reader and in its title. */
  label: string;
  /** Of a row, whose column says what the list is: the list alone. */
  bare?: boolean;
  hint?: string;
  value: string | undefined;
  options: { id: string; title: string }[];
  /** A change at work or the model being fitted: the choice waits. */
  busy: boolean;
  onChange: (id: string) => void;
}) {
  if (options.length <= 1) return <span className="text-sm text-muted-foreground">{options[0]?.title ?? "—"}</span>;
  return (
    <label className="flex min-w-0 items-center gap-1.5 text-xs text-muted-foreground" title={hint ?? label}>
      <span className={bare ? "sr-only" : "shrink-0"}>{label}</span>
      <select
        value={value ?? ""}
        disabled={busy}
        onChange={(e) => onChange(e.target.value)}
        className="h-8 min-w-0 flex-1 rounded-md border border-input bg-transparent px-1.5 text-sm text-foreground outline-none focus-visible:border-ring disabled:opacity-50 dark:bg-input/30"
      >
        {options.map((o) => (
          <option key={o.id} value={o.id}>
            {o.title}
          </option>
        ))}
      </select>
    </label>
  );
}

/** When a model was fitted and how long it took; of one never fitted, that it is being fitted or waits for what to learn from. */
export function FittedLine({ m }: { m: ModelState }) {
  const { t } = useTranslation("model");
  if (m.fittedAt === undefined) return <span>{m.running ? t("ModelsScreen.fitting") : t("ModelsScreen.notFitted")}</span>;
  return (
    <span>
      {t("ModelsScreen.fittedAt", { date: formatDate(m.fittedAt) })}
      {m.millis !== undefined && ` · ${t("ModelsScreen.took", { duration: took(m.millis, t) })}`}
    </span>
  );
}

/** The changes of no word of the user's counted beside a model since it was fitted, and at how many it is fitted again: an item of a list. */
export function AutoChanges({ m }: { m: ModelState }) {
  const { t } = useTranslation("model");
  if (m.autoChanges === undefined) return null;
  return <li className="text-muted-foreground">{t("ModelsScreen.autoChanges", { count: m.autoChanges, due: m.autoChangesDue ?? 0 })}</li>;
}

/**
 * The columns every row of the models shares — its name, its method, its quality, its actions —, laid on the list that
 * holds them: each row takes them as its own (a subgrid), so a column stands where it stands in every row, however
 * long a row's words or how many its buttons. Narrower, the actions go under; on a phone, everything one under another.
 */
export const MODEL_ROWS = "grid grid-cols-1 md:grid-cols-[minmax(13rem,1fr)_minmax(11rem,16rem)_12rem] xl:grid-cols-[minmax(13rem,1fr)_minmax(11rem,16rem)_12rem_auto]";

/**
 * A MODEL OF THE USER'S ANSWERS AS A ROW, every one alike (docs/models-screen.md): its status, its name, what it learns
 * from and when it was fitted, the choice of its method, its quality, its actions; pressed, its details unfold under
 * it — what it is, what it learnt from by the word, the settings chosen and tried, what is its own ([details]). Whether
 * a row is unfolded is kept in the browser.
 */
export function ModelRow({
  m,
  title,
  about,
  learnt,
  choice,
  actions,
  notes = [],
  tried = true,
  details,
}: {
  m: ModelState;
  title: string;
  /** What the model is and what it learns from, in full. */
  about: string;
  /** How much it learnt from, in a few words. */
  learnt?: string;
  /** The choice of its method ([MethodChoice]), if it has one. */
  choice?: ReactNode;
  actions: ReactNode;
  /** What else is told of its last fitting: unfolded with its details. */
  notes?: string[];
  /** The settings the search tried shown with the details: none where the details show them their own way. */
  tried?: boolean;
  details?: ReactNode;
}) {
  const { t } = useTranslation("model");
  const [open, setOpen] = usePref(`models.open.${m.id}`, false);
  const status = statusOf(m);
  return (
    <section className="col-span-full grid grid-cols-subgrid border-t first:border-t-0">
      <div className="col-span-full grid grid-cols-subgrid items-center gap-x-4 gap-y-2 p-3">
        <button type="button" className="flex min-w-0 items-start gap-2 text-left" onClick={() => setOpen(!open)} aria-expanded={open}>
          <span className="mt-1.5">
            <StatusMark status={status} />
          </span>
          <span className="flex min-w-0 flex-col">
            <span className="flex items-center gap-1 font-semibold">
              {title}
              <ChevronDownIcon className={cn("size-4 shrink-0 text-muted-foreground transition-transform", open && "rotate-180")} />
            </span>
            <span className="text-xs text-muted-foreground">
              {learnt && `${learnt} · `}
              <FittedLine m={m} />
              {status === "stale" && <span className="text-maybe"> · {t("ModelsScreen.status.stale")}</span>}
            </span>
          </span>
        </button>
        <div className="min-w-0">{choice}</div>
        <div className="min-w-0">{m.quality ? <QualityShown q={m.quality} baseline={m.baseline} /> : <span className="text-sm text-muted-foreground">—</span>}</div>
        <div className="flex flex-wrap items-center gap-1 md:col-span-3 md:justify-end xl:col-span-1">{actions}</div>
      </div>
      {open && (
        <div className="col-span-full flex min-w-0 flex-col gap-3 border-t border-dashed px-3 pt-2 pb-4 md:pl-8">
          <p className="text-sm text-muted-foreground">{about}</p>
          {status === "stale" && <p className="text-sm text-maybe">{t("ModelsScreen.stale")}</p>}
          {(notes.length > 0 || m.autoChanges !== undefined || Object.keys(m.settings).length > 0) && (
            <ul className="flex flex-wrap gap-x-4 gap-y-1 text-sm">
              {Object.keys(m.settings).length > 0 && (
                <li className="tabular-nums">
                  {t("ModelsScreen.chosen")} {settingsText(m.settings, t("ModelsScreen.parameter"))}
                </li>
              )}
              {notes.map((n) => (
                <li key={n} className="text-muted-foreground">
                  {n}
                </li>
              ))}
              <AutoChanges m={m} />
            </ul>
          )}
          {tried && m.tried.length > 0 && <TriedSettings m={m} />}
          {details}
        </div>
      )}
    </section>
  );
}
