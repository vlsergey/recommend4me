import { CheckIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { AsyncButton } from "@/components/AsyncButton";
import { cn } from "@/lib/utils";
import { AnsweredBy } from "./FacetAnswers";
import type { Corrections } from "./useCorrections";

/**
 * By a "No other …" an AI agent pressed (docs/tagging.md, section 2a): "AI" in small print, the agent in its title, and
 * the owner's ✓ making the mark the owner's — the button itself pressed again takes it back, as the owner's own.
 */
export function AgentComplete({ facet, agent, corrections }: { facet: string; agent: string; corrections: Corrections }) {
  const { t } = useTranslation("correction");
  return (
    <>
      <AnsweredBy agent={agent} title={t("AgentComplete.byAgent", { agent })} />
      <AsyncButton
        variant="ghost"
        size="icon-xs"
        className={cn("size-5 rounded-sm text-yes pointer-coarse:size-11")}
        title={t("AgentComplete.confirm")}
        onClick={() => corrections.setComplete(facet, true)}
        icon={<CheckIcon className="size-3 pointer-coarse:size-4" />}
      />
    </>
  );
}
