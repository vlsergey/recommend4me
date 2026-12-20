import { useQuery, useQueryClient } from "@tanstack/react-query";
import { Loader2Icon } from "lucide-react";
import { useMemo } from "react";
import { useTranslation } from "react-i18next";
import { api, ensureOk, unwrap } from "@/api/client";
import { AsyncButton } from "@/components/AsyncButton";
import { useCalmUpdates } from "@/lib/useCalmUpdates";

const path = "/api/launcher/plugin-decisions";
const queryKey = ["plugin-decisions"];

export function PluginDecisions() {
  const { t } = useTranslation("settings");
  const client = useQueryClient();
  const rules = useQuery({ queryKey, queryFn: async () => unwrap(await api.GET(path)) });
  const entries = useMemo(() => rules.data && Object.entries(rules.data), [rules.data]);
  const { shown, locked, rowRef, remove } = useCalmUpdates(entries, ([id]) => id, (a, b) => a[1] === b[1]);
  const forget = async (plugin: string) => {
    ensureOk(await api.DELETE(path, { params: { query: { plugin } } }));
    remove([plugin]);
    await client.invalidateQueries({ queryKey });
  };
  if (rules.isError) return <p className="text-sm text-destructive">{t("Plugins.error")}</p>;
  if (!shown?.length) return null;
  return (
    <section aria-busy={locked} className="space-y-2 rounded-lg border p-3 aria-busy:pointer-events-none">
      <h3 className="flex items-center gap-2 font-semibold">{t("Plugins.title")}{locked && <Loader2Icon className="size-4 animate-spin" />}</h3>
      <p className="text-sm text-muted-foreground">{t("Plugins.next")}</p>
      {shown.map(([plugin, rule]) => (
        <div key={plugin} ref={rowRef(plugin)} className="flex flex-wrap items-center justify-between gap-2 border-t pt-2">
          <div className="min-w-0">
            <strong className="break-all">{plugin === "*" ? t("Plugins.all") : plugin}</strong>
            <p className="text-sm text-muted-foreground">
              {rule === "UNTIL_FIXED" ? t("Plugins.fixed") : rule.startsWith("SKIP_VERSION ") ? t("Plugins.version", { hash: rule.split(" ")[1]?.slice(0, 12) }) : t("Plugins.allow")}
            </p>
          </div>
          <AsyncButton disabled={locked} variant="outline" size="sm" onClick={() => forget(plugin)}>{t("Plugins.forget")}</AsyncButton>
        </div>
      ))}
    </section>
  );
}
