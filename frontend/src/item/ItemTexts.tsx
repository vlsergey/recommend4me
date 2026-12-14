import { useState } from "react";
import { ChevronDownIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import type { SourceInfo, TextValue } from "@/api/client";
import { label } from "@/i18n/label";
import { pressKeys } from "@/lib/pressKeys";
import { cn } from "@/lib/utils";

/** A text longer than this is cut to a few lines until opened: the length of a screen's paragraph, not meaning. */
const LONG = 600;

/**
 * The texts of the item as its site gives them: what the work is about first (its source's DESCRIPTION), open, a long
 * one cut until clicked; everything else — notes, changelogs, details — folded under its label, a spoiler marked so.
 */
export function ItemTexts({ texts, source }: { texts: TextValue[]; source?: SourceInfo }) {
  const roleOf = (key: string) => source?.texts.find((t) => t.key === key)?.role;
  const describing = texts.filter((t) => roleOf(t.key) === "DESCRIPTION");
  const rest = texts.filter((t) => roleOf(t.key) !== "DESCRIPTION");
  return (
    <>
      {describing.map((t) => (
        <ItemText key={t.key} text={t} folded={false} />
      ))}
      {rest.length > 0 && (
        <div className="flex flex-col gap-2">
          {rest.map((t) => (
            <ItemText key={t.key} text={t} folded />
          ))}
        </div>
      )}
    </>
  );
}

function ItemText({ text, folded }: { text: TextValue; folded: boolean }) {
  const { t } = useTranslation("item");
  const [open, setOpen] = useState(!folded && !text.spoiler);
  const [whole, setWhole] = useState(false);
  const foldable = folded || text.spoiler;
  const long = text.content.length > LONG;
  return (
    <section>
      <div className={cn("flex items-center gap-1", open && "mb-1")}>
        {foldable ? (
          <button type="button" className="inline-flex items-center gap-1 text-sm font-semibold hover:underline" onClick={() => setOpen(!open)} aria-expanded={open}>
            <ChevronDownIcon className={open ? "size-4" : "size-4 -rotate-90"} />
            {label(text.labelKey)}
            {text.spoiler && <span className="font-normal text-muted-foreground">· {t("ItemText.spoiler")}</span>}
          </button>
        ) : (
          <h4 className="text-sm font-semibold">{label(text.labelKey)}</h4>
        )}
      </div>
      {open && (
        <p
          role={long ? "button" : undefined}
          tabIndex={long ? 0 : undefined}
          className={cn("text-sm leading-relaxed whitespace-pre-line text-foreground/90", long && !whole && "line-clamp-6 cursor-pointer")}
          onClick={() => long && setWhole(!whole)}
          onKeyDown={long ? pressKeys(() => setWhole(!whole)) : undefined}
          title={long && !whole ? t("ItemText.showWhole") : undefined}
        >
          {text.content}
        </p>
      )}
    </section>
  );
}
