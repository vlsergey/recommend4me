import { CheckIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { AsyncButton } from "@/components/AsyncButton";
import { AgentComplete } from "@/correction/AgentComplete";
import type { Corrections } from "@/correction/useCorrections";

/** Which values a "No other …" button is about: it picks the button's text and hints. */
type AllNamedKind = "universes" | "mainCharacters" | "secondaryCharacters" | "pairings";

/**
 * "No other …": the user's word that the work's values of the facet are all named — the others
 * are taken from it, not offered and rejected for the model; pressed again, taken back. Said by an
 * AI agent ([saidBy]), quietly marked so, the owner's ✓ by it making it the owner's.
 */
export function AllNamed({
  facet,
  named,
  complete,
  saidBy,
  corrections,
}: {
  facet: string;
  /** What the values are, for the button's text and hints: "No other universes". */
  named: AllNamedKind;
  complete: boolean;
  /** The AI agent that said it, none of the owner. */
  saidBy?: string | null;
  corrections: Corrections;
}) {
  const { t } = useTranslation("universe");
  const button = (
    <AsyncButton
      size="sm"
      variant={complete ? "secondary" : "ghost"}
      aria-pressed={complete}
      onClick={() => corrections.setComplete(facet, !complete)}
      icon={complete ? <CheckIcon /> : undefined}
      title={complete ? t(`AllNamed.${named}CompleteHint`) : t(`AllNamed.${named}OpenHint`)}
    >
      {t(`AllNamed.${named}`)}
    </AsyncButton>
  );
  if (!complete || !saidBy) return button;
  return (
    <span className="inline-flex items-center gap-1">
      {button}
      <AgentComplete facet={facet} agent={saidBy} corrections={corrections} />
    </span>
  );
}
