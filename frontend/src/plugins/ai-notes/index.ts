import type { PluginModule } from "../workTabs";
import { NotesTab } from "./NotesTab";

/** The plugin of the notes of the AI agents (docs/tagging.md): its tab of the screen of a work. */
export const workTabs: PluginModule["workTabs"] = { notes: NotesTab };
