import type { ComponentType } from "react";
import { useQuery } from "@tanstack/react-query";
import { api, unwrap, type ItemDetails, type ItemFacet, type ItemRef } from "@/api/client";
import { TabsTrigger } from "@/components/ui/tabs";
import { label } from "@/i18n/label";
import { usePluginNamespaces } from "@/i18n/usePluginNamespaces";

/** What a plugin's tab of the screen of a work is given: the item shown, the work's details and its facets once made. */
export type WorkTabProps = { item: ItemRef; details: ItemDetails; facets: ItemFacet[] | undefined };

/**
 * A MODULE OF A PLUGIN in the web interface, `plugins/<id>/index.ts` — the id the plugin's (`GET /api/plugins`): its
 * tabs of the screen of a work by their keys. The interface holds the modules it was built with; the application lists
 * the plugins it holds; a tab of both is shown, so neither asks what the other is.
 */
export type PluginModule = { workTabs?: Record<string, ComponentType<WorkTabProps>> };

const MODULES: Record<string, PluginModule> = Object.fromEntries(
  Object.entries(import.meta.glob<PluginModule>("./*/index.ts", { eager: true })).map(([path, module]) => [path.split("/")[1], module]),
);

/** The view of the left page a plugin's tab is: "plugin:<id>:<key>". */
export type PluginView = `plugin:${string}:${string}`;

type PluginTab = { view: PluginView; plugin: string; label: string; component: ComponentType<WorkTabProps> };

/** The tabs of the screen of a work the plugins add whose modules the interface holds, once their words are read. */
function usePluginWorkTabs(): PluginTab[] {
  const plugins = useQuery({ queryKey: ["plugins"], queryFn: async () => unwrap(await api.GET("/api/plugins")), staleTime: Number.POSITIVE_INFINITY });
  const tabs = (plugins.data ?? []).flatMap((p) =>
    p.workTabs.flatMap((tab) => {
      const component = MODULES[p.id]?.workTabs?.[tab.key];
      return component ? [{ view: `plugin:${p.id}:${tab.key}` as PluginView, plugin: p.id, label: `${p.id}:${tab.label}`, component }] : [];
    }),
  );
  // A tab is never shown by its key: its words read before it is drawn
  const worded = usePluginNamespaces(tabs.map((t) => t.plugin));
  return worded ? tabs : [];
}

/** The plugins' tabs among the tabs of the left page of a work. */
export function PluginTabTriggers() {
  return usePluginWorkTabs().map((tab) => (
    <TabsTrigger key={tab.view} value={tab.view}>
      {label(tab.label)}
    </TabsTrigger>
  ));
}

/** The plugin's tab [view] shown, when it is one. */
export function PluginTabView({ view, ...props }: WorkTabProps & { view: string }) {
  const Tab = usePluginWorkTabs().find((t) => t.view === view)?.component;
  return Tab ? <Tab {...props} /> : null;
}
