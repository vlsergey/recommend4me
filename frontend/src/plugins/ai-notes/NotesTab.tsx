import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { ExternalLinkIcon, EyeIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { sameItem, unwrap, type TagGroupKey } from "@/api/client";
import { Button } from "@/components/ui/button";
import { label, sourceShort, sourceTitle } from "@/i18n/label";
import { groupOf, spoilerGroups, useTagGroups } from "@/tag/tagGroups";
import type { WorkTabProps } from "../workTabs";
import { notesApi, type AgentDecision, type WorkDigest, type WorkStatement } from "./api";

/** The words of the plugin, its namespace read before its tab is drawn. */
const w = (key: string, params?: Record<string, unknown>) => label(`ai-notes:${key}`, params);

/**
 * THE NOTES OF THE AI AGENTS ON THE WORK, a tab of its screen (docs/tagging.md, sections 2 and 5): what the readers said
 * it has, field by field — the tags by their groups in their order, a spoiler group's behind an eye on a work not graded
 * (docs/ui.md, section 16) —, each with its quote and the chapter it rests on; the work told chapter by chapter; the
 * decisions on its statements and completed fields. Read as the tab opens: the agents alone write them.
 */
export function NotesTab({ item, details: d, facets }: WorkTabProps) {
  const path = { params: { path: { source: item.source, item: item.item } } };
  const statements = useQuery({
    queryKey: ["ai-notes", "statements", item.source, item.item],
    queryFn: async () => unwrap(await notesApi.GET("/api/plugins/ai-notes/items/{source}/{item}/statements", path)),
  });
  const digests = useQuery({
    queryKey: ["ai-notes", "digests", item.source, item.item],
    queryFn: async () => unwrap(await notesApi.GET("/api/plugins/ai-notes/items/{source}/{item}/digests", path)),
  });
  const decisions = useQuery({
    queryKey: ["ai-notes", "decisions", item.source, item.item],
    queryFn: async () => unwrap(await notesApi.GET("/api/plugins/ai-notes/items/{source}/{item}/decisions", path)),
  });
  const said = statements.data ?? [];
  const told = digests.data ?? [];
  const decided = decisions.data ?? [];
  if (statements.isLoading || digests.isLoading || decisions.isLoading) return null;
  if (said.length === 0 && told.length === 0 && decided.length === 0) return <p className="text-sm text-muted-foreground">{w("Notes.none")}</p>;
  const fields = [...new Set(said.map((s) => s.facet))];
  const fieldName = (facet: string) => {
    const f = facets?.find((x) => x.facet === facet);
    return f ? label(f.labelKey) : facet;
  };
  const partName = (digest: WorkDigest, part: string) => (sameItem(digest, item) ? (d.parts.find((p) => p.partId === part)?.title ?? part) : part);
  return (
    <div className="flex flex-col gap-4 text-sm">
      {said.length > 0 && (
        <section className="flex flex-col gap-2" aria-label={w("Statements.title", { n: said.length })}>
          <h3 className="text-xs font-medium text-muted-foreground">{w("Statements.title", { n: said.length })}</h3>
          {fields.map((facet) => {
            const of = said.filter((s) => s.facet === facet);
            const tags = of.some((s) => s.group != null);
            return (
              <div key={facet} className="flex flex-col gap-1">
                <span className="text-xs font-medium">{fieldName(facet)}</span>
                {tags ? <ByGroups statements={of} graded={d.summary.grade != null} /> : <Statements statements={of} />}
              </div>
            );
          })}
        </section>
      )}
      {told.length > 0 && (
        <section className="flex flex-col gap-1">
          <h3 className="text-xs font-medium text-muted-foreground">{w("Digests.title", { n: told.length })}</h3>
          <ol className="flex flex-col gap-2">
            {told.map((g) => (
              <li key={g.id} className="flex flex-col gap-0.5">
                <span className="text-xs text-muted-foreground" title={w("Statements.reader", { reader: g.reader })}>
                  {!sameItem(g, item) && <span title={sourceTitle(g.source)}>{sourceShort(g.source)} · </span>}
                  {g.firstPart === g.lastPart ? partName(g, g.firstPart) : w("Digests.parts", { first: partName(g, g.firstPart), last: partName(g, g.lastPart) })}
                </span>
                <p className="whitespace-pre-line">{g.text}</p>
              </li>
            ))}
          </ol>
        </section>
      )}
      {decided.length > 0 && (
        <section className="flex flex-col gap-1">
          <h3 className="text-xs font-medium text-muted-foreground">{w("Decisions.title", { n: decided.length })}</h3>
          <ul className="flex flex-col gap-1">
            {decided.map((x) => (
              <Decision key={x.id} decision={x} fieldName={fieldName} />
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}

/**
 * The statements of the tags by their groups in their order; a spoiler group's on a work not graded behind an eye that
 * tells how many it hides, opened for the work while it is open.
 */
function ByGroups({ statements, graded }: { statements: WorkStatement[]; graded: boolean }) {
  const { t } = useTranslation("tag");
  const groups = useTagGroups();
  const [opened, setOpened] = useState<ReadonlySet<TagGroupKey>>(new Set());
  // A spoiler never shows for a moment and goes: drawn once the groups are read
  if (!groups.data) return null;
  const spoilers = spoilerGroups(groups.data);
  const of = (s: WorkStatement) => groupOf({ group: s.group as TagGroupKey | undefined });
  return groups.data
    .filter((g) => statements.some((s) => of(s) === g.key))
    .map((g) => {
      const mine = statements.filter((s) => of(s) === g.key);
      const closed = !graded && spoilers.has(g.key) && !opened.has(g.key);
      return (
        <div key={g.key} data-group={g.key} className="flex flex-col gap-0.5">
          <span className="text-[11px] text-muted-foreground">{t(`Group.${g.key}`)}</span>
          {closed ? (
            <Button variant="outline" size="xs" className="self-start" onClick={() => setOpened(new Set([...opened, g.key]))} title={w("Statements.spoiler")}>
              <EyeIcon className="size-3" /> {w("Statements.open", { n: mine.length })}
            </Button>
          ) : (
            <Statements statements={mine} />
          )}
        </div>
      );
    });
}

/**
 * Statements, each its text, the role of a character, the quote it rests on and its place as a link opening the chapter
 * at the quote, the values found saying it or the tag it proposes, the values it rules out crossed out — why in their
 * title.
 */
function Statements({ statements }: { statements: WorkStatement[] }) {
  return (
    <ul className="flex flex-col gap-0.5 border-l-2 border-primary/30 pl-2 text-xs">
      {statements.map((s) => (
        <li key={s.id} className="break-words" title={w("Statements.reader", { reader: s.reader })}>
          {s.text}
          {s.role && <span className="text-muted-foreground"> · {w(`Statements.role.${s.role}`)}</span>}
          {s.quote && (
            <>
              {" "}
              <q className="text-muted-foreground italic">{s.quote}</q>
            </>
          )}
          {s.url ? (
            <>
              {" "}
              <a href={s.url} target="_blank" rel="noreferrer" className="inline-flex items-center gap-0.5 text-muted-foreground underline-offset-2 hover:text-foreground hover:underline">
                {s.place ?? w("Statements.place")}
                <ExternalLinkIcon className="size-3" />
              </a>
            </>
          ) : (
            s.place && <span className="text-muted-foreground"> — {s.place}</span>
          )}
          {s.values.length > 0 && <span className="text-muted-foreground"> → {s.values.map((v) => v.name).join(", ")}</span>}
          {s.rejected.map((r) => (
            <span key={r.key} className="text-muted-foreground" title={w("Statements.rejected", { why: r.why })}>
              {" ✕ "}
              <s>{r.name}</s>
            </span>
          ))}
          {s.proposed && <span className="text-muted-foreground"> · {w("Statements.proposed", { name: s.proposed })}</span>}
        </li>
      ))}
    </ul>
  );
}

/** A decision of the agents: its kind, why, the rule it followed, the reviewer's verdict, undone when it was. */
function Decision({ decision: x, fieldName }: { decision: AgentDecision; fieldName: (facet: string) => string }) {
  return (
    <li className={x.undoneAt ? "text-xs text-muted-foreground line-through" : "text-xs"} title={w("Decisions.by", { agent: x.agent })}>
      <span className="font-medium">
        {x.kind === "fieldComplete" && x.subject.facet && <>{fieldName(x.subject.facet)} — </>}
        {w(`Decisions.kind.${x.kind}`)}
      </span>
      {x.why && <> — {x.why}</>}
      <span className="text-muted-foreground"> · {w("Decisions.rule", { rule: x.rule, version: x.ruleVersion })}</span>
      {x.reviewed && <span className="text-muted-foreground"> · {w(`Decisions.review.${x.reviewed}`)}</span>}
      {x.undoneAt && <span className="text-muted-foreground"> · {w("Decisions.undone")}</span>}
    </li>
  );
}
