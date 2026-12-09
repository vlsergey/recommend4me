import createClient from "openapi-fetch";
import { currentLocale } from "@/i18n/i18n";
import type { components, paths } from "./schema";

/** The plugin's own API, `/api/plugins/ai-notes/…`, typed by its description (`plugins/ai-notes/api/openapi.yaml`). */
export const notesApi = createClient<paths>({ baseUrl: "" });

notesApi.use({
  onRequest({ request }) {
    request.headers.set("Accept-Language", currentLocale());
    return request;
  },
});

type Schemas = components["schemas"];
export type WorkStatement = Schemas["WorkStatement"];
export type WorkDigest = Schemas["WorkDigest"];
export type AgentDecision = Schemas["AgentDecision"];
