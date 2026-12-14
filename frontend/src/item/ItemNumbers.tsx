import { useTranslation } from "react-i18next";
import type { NumberValue } from "@/api/client";
import { numberShown } from "@/i18n/format";
import { label } from "@/i18n/label";

/** The numbers of the item as its site gives them, to read. */
export function ItemNumbers({ numbers }: { numbers: NumberValue[] }) {
  const { t } = useTranslation("item");
  if (numbers.length === 0) return null;
  return (
    <section>
      <h4 className="mb-2 text-sm font-semibold">{t("ItemNumbers.heading")}</h4>
      <dl className="grid grid-cols-[auto_minmax(0,1fr)] items-center gap-x-3 gap-y-1 text-sm">
        {numbers.map((n) => (
          <div key={n.key} className="contents">
            <dt className="text-muted-foreground">{label(n.labelKey)}</dt>
            <dd className="flex min-w-0 items-center gap-1">
              <span className="tabular-nums">{numberShown(n.value, n.yesNo)}</span>
            </dd>
          </div>
        ))}
      </dl>
    </section>
  );
}
