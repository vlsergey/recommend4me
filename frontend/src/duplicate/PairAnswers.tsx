import { useState } from "react";
import { ChevronDownIcon, Loader2Icon, Undo2Icon } from "lucide-react";
import { useTranslation } from "react-i18next";
import type { DuplicatePair } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Button } from "@/components/ui/button";
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from "@/components/ui/dropdown-menu";
import { RELATED, VERDICTS, type Verdict } from "./verdicts";

/**
 * THE USER'S WORDS ON A PAIR OF WORKS, wherever a pair is shown — a row of the screen of duplicates, the window of a pair
 * opened from the pairs of two authors: one work and different works as buttons, the related works behind a drop-down
 * ([Related]), the taking back always in its place; the word given marked. "Different" is refused of two works one
 * series of a site holds.
 */
export function PairAnswers({
  pair: p,
  locked,
  answer,
  unanswer,
}: {
  pair: DuplicatePair;
  /** The rows moving: the buttons shown disabled, the reason no press is taken. */
  locked: boolean;
  answer: (verdict: Verdict) => Promise<void>;
  unanswer: () => Promise<void>;
}) {
  const { t } = useTranslation("duplicate");
  return (
    <div className="ml-auto flex flex-wrap gap-1.5">
      {VERDICTS.map(({ verdict, icon, word }) => (
        <AsyncButton
          key={verdict}
          size="sm"
          variant={p.answer === verdict ? "default" : "outline"}
          icon={icon}
          disabled={locked || p.answer === verdict || (verdict === "DIFFERENT" && p.heldBySites === true)}
          title={t(verdict === "DIFFERENT" && p.heldBySites ? "PairRow.differentHeldHint" : `PairRow.${word}Hint`)}
          onClick={() => answer(verdict)}
        >
          {t(`PairRow.${word}`)}
        </AsyncButton>
      ))}
      {p.derived && (
        <span className="self-center text-xs text-muted-foreground" title={t("PairRow.derivedHint")}>
          {t("PairRow.derived")}
        </span>
      )}
      <Related answered={p.answer} locked={locked} answer={answer} />
      {/* Always in its place, of no answer disabled: a word given moves no button */}
      <AsyncButton size="sm" variant="ghost" icon={<Undo2Icon />} disabled={locked || !p.answer} title={t("PairRow.unanswerHint")} onClick={unanswer}>
        {t("PairRow.unanswer")}
      </AsyncButton>
    </div>
  );
}

/**
 * The answers of related works — a translation, a part — behind a drop-down: not beside the buttons
 * of one work and different works, which most pairs take. The one given names the drop-down, marked;
 * the drop-down is at work while its own answer is.
 */
function Related({ answered, locked, answer }: { answered?: Verdict; locked: boolean; answer: (verdict: Verdict) => Promise<void> }) {
  const { t } = useTranslation("duplicate");
  const [busy, setBusy] = useState(false);
  const given = RELATED.find((r) => r.verdict === answered);
  const choose = async (verdict: Verdict) => {
    setBusy(true);
    try {
      await answer(verdict);
    } finally {
      setBusy(false);
    }
  };
  return (
    <DropdownMenu>
      <DropdownMenuTrigger
        render={<Button size="sm" variant={given ? "default" : "outline"} disabled={locked || busy} title={t("PairRow.relatedHint")} />}
      >
        {busy ? <Loader2Icon className="animate-spin" /> : given?.icon}
        {given ? t(`PairRow.${given.word}`) : t("PairRow.related")}
        <ChevronDownIcon className="opacity-60" />
      </DropdownMenuTrigger>
      <DropdownMenuContent className="w-auto">
        {RELATED.map(({ verdict, icon, word }) => (
          <DropdownMenuItem key={verdict} disabled={answered === verdict} title={t(`PairRow.${word}Hint`)} onClick={() => void choose(verdict)}>
            {icon} {t(`PairRow.${word}`)}
          </DropdownMenuItem>
        ))}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
