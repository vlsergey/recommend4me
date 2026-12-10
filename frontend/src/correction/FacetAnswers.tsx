import { CheckIcon, Undo2Icon, XIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import type { FacetValueInfo } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { cn } from "@/lib/utils";
import type { Corrections } from "./useCorrections";

/** A small button inside a chip; a finger's size on a touch screen. */
const BUTTON = "size-4 rounded-sm pointer-coarse:size-11";

/** A chip the buttons are in: as high as they are on a touch screen, a long name wrapped within the room, never cut. */
export const CHIP_TOUCH = "h-auto min-h-5 max-w-full whitespace-normal pointer-coarse:min-h-11 pointer-coarse:text-sm";

/** A button by a line of values — "✓ all", 🔍, "…", the eye of the spoilers: as high as a chip, a finger's size on a touch screen. */
export const SMALL_BUTTON = "h-5 px-1.5 pointer-coarse:h-11 pointer-coarse:px-2.5 pointer-coarse:text-sm";

/**
 * "AI" in small print by a value an AI agent answered on, not the owner — quiet, the agent in its title: the owner's ✓
 * or ✕ on it makes the answer theirs (docs/tagging.md, section 2a).
 */
export function AnsweredBy({ agent }: { agent: string }) {
  const { t } = useTranslation("correction");
  return (
    <span className="cursor-help text-[10px] text-muted-foreground" title={t("FacetAnswers.byAgent", { agent })}>
      {t("FacetAnswers.agent")}
    </span>
  );
}

/**
 * The user's word on a value of a facet, inside its chip: ✓ the work has it, ✕ it has it not — for
 * a value the user has not answered on, and a suggested one ([corrected] undefined). A value the
 * user confirmed or added says so by its look; the one button it keeps takes the word back, shown
 * when the chip is pointed at — always on a touch screen. One the user took away is crossed out and ↺ brings it back. A tag
 * the work has only by a tag under it the user said it has ([impliedByAnswer]) takes no answer: it is the work's while
 * that answer is. One shown only by a tag under it the site or the model gives takes a yes and a no of its own. An answer
 * an AI agent gave ([saidBy]) takes the owner's ✓ and ✕, either making the answer the owner's.
 */
export function FacetAnswers({
  facet,
  value,
  corrections,
}: {
  facet: string;
  value: { key: string; tag?: number; universe?: number; corrected?: FacetValueInfo["corrected"]; impliedByAnswer?: boolean; saidBy?: string };
  corrections: Corrections;
}) {
  const { t } = useTranslation("correction");
  // A tag and a universe are answered on by their numbers
  const { tag, universe } = value;
  const answer = (added: boolean) =>
    tag !== undefined
      ? corrections.answerTag({ tag }, added)
      : universe !== undefined
        ? corrections.answerUniverse(universe, added)
        : corrections.setFacet(facet, { key: value.key }, added);
  const takeBack = () =>
    tag !== undefined ? corrections.takeBackTag(tag) : universe !== undefined ? corrections.takeBackUniverse(universe) : corrections.resetFacet(facet, value.key);

  // An agent's answer: the owner's yes or no in its place
  if (value.corrected && value.saidBy) return <YesNo answer={answer} />;
  if (value.corrected === "REMOVED")
    return <AsyncButton variant="ghost" size="icon-xs" className={BUTTON} title={t("FacetAnswers.restore")} onClick={takeBack} icon={<Undo2Icon className="size-3 pointer-coarse:size-4" />} />;
  if (value.corrected === "ADDED" || value.corrected === "CONFIRMED")
    return (
      <AsyncButton
        variant="ghost"
        size="icon-xs"
        className={cn(BUTTON, "text-muted-foreground opacity-0 group-hover:opacity-100 focus-visible:opacity-100 pointer-coarse:opacity-100")}
        title={value.corrected === "ADDED" ? t("FacetAnswers.removeAdded") : t("FacetAnswers.withdraw")}
        onClick={takeBack}
        icon={<XIcon className="size-3 pointer-coarse:size-4" />}
      />
    );
  if (value.impliedByAnswer) return null;
  return <YesNo answer={answer} />;
}

/** ✓ the work has the value, ✕ it has it not: the owner's word. */
function YesNo({ answer }: { answer: (added: boolean) => Promise<void> }) {
  const { t } = useTranslation("correction");
  return (
    <>
      <AsyncButton
        variant="ghost"
        size="icon-xs"
        className={cn(BUTTON, "text-yes")}
        title={t("FacetAnswers.yes")}
        onClick={() => answer(true)}
        icon={<CheckIcon className="size-3 pointer-coarse:size-4" />}
      />
      <AsyncButton
        variant="ghost"
        size="icon-xs"
        className={cn(BUTTON, "text-destructive")}
        title={t("FacetAnswers.no")}
        onClick={() => answer(false)}
        icon={<XIcon className="size-3 pointer-coarse:size-4" />}
      />
    </>
  );
}
