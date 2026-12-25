# The application: `app`

`app.mv.db` — The application's own database, one of it: its settings and the settings and job states of every source,
and the queue of its computations with their last runs.

| Table | What it holds |
|---|---|
| `setting` | a setting by its name ("encoder.text", "source.<id>.…", "job.<id>.running"), its value as text |
| `task` | One row per kind and scope (common, type or source), with its status, plan number, due time, reasons and priority. The plan time (`planned_since`) and optional text position (`next_anchor`) are independent. Each owner resumes its pending plans on startup. The row also records the last run's plan time and position (`last_planned_since`, `last_anchor`), start and end, outcome, continuation, reasons and results, and the durations of the last five runs that were not given up. |

The diagram is made of the migrations by `SchemaDocsTest`: change it with them.

```mermaid
erDiagram
    setting {
        VARCHAR name PK
        CLOB content "null"
    }
    task {
        VARCHAR what
        VARCHAR scope
        VARCHAR type_id "null"
        VARCHAR source_id "null"
        VARCHAR status
        TIMESTAMPTZ planned_since "null"
        TIMESTAMPTZ due "null"
        VARCHAR reasons "null"
        VARCHAR priority "null"
        BIGINT plan_no "null"
        TIMESTAMPTZ last_planned_since "null"
        TIMESTAMPTZ last_began "null"
        TIMESTAMPTZ last_ended "null"
        VARCHAR last_outcome "null"
        BOOLEAN last_went_on "null"
        VARCHAR last_reasons "null"
        VARCHAR last_results "null"
        BIGINT_ARRAY durations "null"
        VARCHAR next_anchor "null"
        VARCHAR last_anchor "null"
    }
```
