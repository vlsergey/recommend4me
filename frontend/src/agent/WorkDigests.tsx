import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { api, sameItem, unwrap, type ItemRef, type PartInfo, type WorkDigest } from "@/api/client";
import { sourceShort, sourceTitle } from "@/i18n/label";

/**
 * THE WORK TOLD CHAPTER BY CHAPTER (docs/tagging.md, section 7a): the digests the AI readers wrote of the portions of
 * the work's items, in the order of their parts — folded, as what the user did not ask for is (docs/ui.md, section 13),
 * and shown only when there are any. A chapter of the item read on the left is named by its title.
 */
export function WorkDigests({ item, parts }: { item: ItemRef; parts: PartInfo[] }) {
  const { t } = useTranslation("agent");
  const digests = useQuery({
    queryKey: ["digests", item.source, item.item],
    queryFn: async () => unwrap(await api.GET("/api/items/{source}/{item}/digests", { params: { path: { source: item.source, item: item.item } } })),
  });
  const list = digests.data ?? [];
  if (list.length === 0) return null;
  const partName = (d: WorkDigest, part: string) => (sameItem(d, item) ? (parts.find((p) => p.partId === part)?.title ?? part) : part);
  return (
    <details className="text-sm">
      <summary className="cursor-pointer text-xs font-medium text-muted-foreground">{t("Digests.title", { n: list.length })}</summary>
      <ol className="mt-1 flex flex-col gap-2">
        {list.map((d) => (
          <li key={d.id} className="flex flex-col gap-0.5">
            <span className="text-xs text-muted-foreground" title={t("Statements.reader", { reader: d.reader })}>
              {!sameItem(d, item) && <span title={sourceTitle(d.source)}>{sourceShort(d.source)} · </span>}
              {d.firstPart === d.lastPart ? partName(d, d.firstPart) : t("Digests.parts", { first: partName(d, d.firstPart), last: partName(d, d.lastPart) })}
            </span>
            <p className="whitespace-pre-line">{d.text}</p>
          </li>
        ))}
      </ol>
    </details>
  );
}
