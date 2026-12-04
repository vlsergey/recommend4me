import { Trash2Icon } from "lucide-react";
import { useTranslation } from "react-i18next";
import type { UniverseEntryRemoval } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";

/**
 * THE REMOVAL OF AN ENTRY OF THE CATALOGUE ASKED TO BE CONFIRMED (#38): the last universe taken
 * off it, the entry leaves the dictionary — the user is told first what goes with it, every count
 * as the application counted it, and what stays; nothing goes till the user confirms it.
 */
export function EntryRemoval({
  name,
  removal,
  onCancel,
  onRemove,
}: {
  /** The entry's name, as the card shows it. */
  name: string;
  /** What the removal takes; none while nothing is asked. */
  removal: UniverseEntryRemoval | null;
  onCancel: () => void;
  onRemove: () => Promise<void>;
}) {
  const { t } = useTranslation("universe");
  return (
    <Dialog open={removal != null} onOpenChange={(open) => !open && onCancel()}>
      <DialogContent className="max-w-md">
        <DialogHeader>
          <DialogTitle>{t("EntryRemoval.title")}</DialogTitle>
          <DialogDescription>{t("EntryRemoval.text", { name })}</DialogDescription>
        </DialogHeader>
        {removal && (
          <ul className="list-disc pl-5 text-sm">
            <li>{t("EntryRemoval.characters", { count: removal.characters })}</li>
            <li>{t("EntryRemoval.answers", { count: removal.answers, works: removal.works })}</li>
            <li>{t("EntryRemoval.names", { count: removal.names })}</li>
            <li>{t("EntryRemoval.choices", { count: removal.choices })}</li>
          </ul>
        )}
        {removal && <p className="text-sm text-muted-foreground">{t("EntryRemoval.elsewhere", { count: removal.elsewhere })}</p>}
        <p className="text-sm">{t("EntryRemoval.final")}</p>
        <DialogFooter>
          <Button variant="outline" onClick={onCancel}>
            {t("EntryRemoval.cancel")}
          </Button>
          <AsyncButton variant="destructive" icon={<Trash2Icon />} onClick={onRemove}>
            {t("EntryRemoval.remove")}
          </AsyncButton>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
