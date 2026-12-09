import { createContext, useContext } from "react";
import { useQuery } from "@tanstack/react-query";
import { ExternalLinkIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, unwrap, type ItemRef, type WorkStatement } from "@/api/client";

/**
 * What the AI readers said the work has (docs/tagging.md, section 2), of every item of it: read with the screen of the
 * work, never again by an answer — the agents alone write them.
 */
export function useWorkStatements(item: ItemRef) {
  return useQuery({
    queryKey: ["statements", item.source, item.item],
    queryFn: async () => unwrap(await api.GET("/api/items/{source}/{item}/statements", { params: { path: { source: item.source, item: item.item } } })),
  });
}

/** The statements of the work shown: every field takes its own, right above the place of answering on it. */
export const WorkStatements = createContext<WorkStatement[]>([]);

/** The statements of the field [field], of the work's ([WorkStatements]), above the place of answering on it. */
export function FieldStatements({ field }: { field: string }) {
  const statements = useContext(WorkStatements).filter((s) => s.facet === field);
  return <StatementList statements={statements} />;
}

/**
 * The AI's statements of a field, a source of it as the sites' words are: each its text, the role of a character, the
 * quote it rests on and its place as a link opening the chapter at the quote, the values found saying it or the tag
 * it proposes.
 */
export function StatementList({ statements }: { statements: WorkStatement[] }) {
  const { t } = useTranslation("agent");
  if (statements.length === 0) return null;
  return (
    <ul className="flex flex-col gap-0.5 border-l-2 border-primary/30 pl-2 text-xs" aria-label={t("Statements.title")}>
      {statements.map((s) => (
        <Statement key={s.id} statement={s} />
      ))}
    </ul>
  );
}

function Statement({ statement: s }: { statement: WorkStatement }) {
  const { t } = useTranslation("agent");
  return (
    <li className="break-words" title={t("Statements.reader", { reader: s.reader })}>
      {s.text}
      {s.role && <span className="text-muted-foreground"> · {t(`Statements.role.${s.role}`)}</span>}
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
            {s.place ?? t("Statements.place")}
            <ExternalLinkIcon className="size-3" />
          </a>
        </>
      ) : (
        s.place && <span className="text-muted-foreground"> — {s.place}</span>
      )}
      {s.values.length > 0 && <span className="text-muted-foreground"> → {s.values.map((v) => v.name).join(", ")}</span>}
      {s.proposed && <span className="text-muted-foreground"> · {t("Statements.proposed", { name: s.proposed })}</span>}
    </li>
  );
}
