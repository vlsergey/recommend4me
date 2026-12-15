# The application: `app`

`app.mv.db` — The application's own database, one of it: its settings and the settings and job states of every source,
and the queue of its computations with their last runs.

| Table | What it holds |
|---|---|
| `setting` | a setting by its name ("encoder.text", "source.<id>.…", "job.<id>.running"), its value as text |
| `task` | the queue of the computations, one row of every kind of work and of what it is of (owner, 2026-12-15): its code (`what`) and its scope — common to every work and site, of a content type (`type_id`), of a source (`source_id`, its type with it) —, the three its key; its status (scheduled, running, done); of a work planned, the anchor of its next run (`next_anchor`: since when it is planned), when it is due, why, its priority and its plan's number — a number below the first of a run of the application is of a run before, planned again at the start by its owner; of its last run, its anchor, when it began and ended, its outcome (done, failed, given up), whether it left the rest to the next run, why it ran and what it told it made (`last_results`); how long its last five runs not given up took (`durations`) |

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
        TIMESTAMPTZ next_anchor "null"
        TIMESTAMPTZ due "null"
        VARCHAR reasons "null"
        VARCHAR priority "null"
        BIGINT plan_no "null"
        TIMESTAMPTZ last_anchor "null"
        TIMESTAMPTZ last_began "null"
        TIMESTAMPTZ last_ended "null"
        VARCHAR last_outcome "null"
        BOOLEAN last_went_on "null"
        VARCHAR last_reasons "null"
        VARCHAR last_results "null"
        BIGINT_ARRAY durations "null"
    }
```
