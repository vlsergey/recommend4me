# The databases

H2, one file per level of data under the data folder ([architecture](../architecture.md#storage)).
The schema of every one, as its migrations (`app/src/main/resources/db/<kind>`) make it — the plugins' own tables left out.
`SchemaDocsTest` keeps the diagrams as the migrations make them.

| Database | File |
|---|---|
| [The application](app.md) | `app.mv.db` |
| [A source](source.md) | `sources/<source>/source.mv.db` |
| [A source's corrections](corrections.md) | `sources/<source>/corrections.mv.db` |
| [A source's ratings](ratings.md) | `sources/<source>/ratings.mv.db` |
| [A content type's model](model.md) | `types/<type>/model.mv.db` |
| [The store of a content type's works' duplicates](work_duplicates.md) (DuckDB) | `types/<type>/work_duplicates.duckdb` |
| [The store of a content type's authors' duplicates](authors_duplicates.md) (DuckDB) | `types/<type>/authors_duplicates.duckdb` |
| [The dictionaries](dictionaries.md) | `dictionaries.mv.db` |
| [The user's preferences](preferences.md) | `preferences.mv.db` |

A plugin may keep a database of its own (`PluginDatabase`), `<name>.mv.db` beside these, documented with the plugin
(`plugins/<plugin>/docs/database/<name>.md`) and kept so by `PluginDatabaseTest`: the notes and decisions of the AI
agents, `agents.mv.db`, are the plugin `ai-notes`'s ([its tables](../../plugins/ai-notes/docs/database/agents.md)).
