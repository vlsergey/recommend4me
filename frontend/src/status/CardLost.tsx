import { useQuery } from "@tanstack/react-query";
import { TriangleAlertIcon } from "lucide-react";
import { useTranslation } from "react-i18next";
import { api, unwrap } from "@/api/client";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/components/ui/tooltip";
import { formatTime } from "@/i18n/format";
import { useTasksRefresh } from "@/task/TaskQueue";

/**
 * THE CARD LOST TO THE APPLICATION, in the header on every screen: its context broken by a sticky error of CUDA, the
 * work on the processor — and the application stopping and starting again of it, the card made anew, or, lost again
 * soon after such a start, going on without the card till started by hand. Read of the status as the background work
 * beside it is ([WorkProgress]), no asking of its own.
 */
export function CardLost() {
  const { t } = useTranslation("status");
  const [every] = useTasksRefresh();
  const status = useQuery({
    queryKey: ["status"],
    queryFn: async () => unwrap(await api.GET("/api/status")),
    refetchInterval: every || false,
  });
  const card = status.data?.card;
  if (!card) return null;
  const words = { error: card.error, time: formatTime(card.lostAt) };
  return (
    <Tooltip>
      <TooltipTrigger render={<span role="alert" className="inline-flex shrink-0 items-center gap-1 text-xs font-medium text-maybe" />}>
        <TriangleAlertIcon className="size-4" />
        <span className="hidden sm:inline">{t(card.restarting ? "CardLost.restarting" : "CardLost.stays")}</span>
      </TooltipTrigger>
      <TooltipContent className="block max-w-sm">{t(card.restarting ? "CardLost.restartingHint" : "CardLost.staysHint", words)}</TooltipContent>
    </Tooltip>
  );
}
