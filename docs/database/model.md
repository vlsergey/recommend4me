# A content type's model: `model`

`types/<type>/model.mv.db` — What is learnt of one content type and made of it: all of it recomputable.

| Table | What it holds |
|---|---|
| `model` | the current model of the grades: its scorer, description and packed state |
| `average_work` | the average work of the type as the last pass of the expectations counted it — the mean and the spread of every vector block and number, the share of every categorical feature, the mean picture — packed, with the format and the basis of the vectors (the encoders, the directions of the sets) it was counted of: what a training reads instead of every work |
| `score_sweep` | where the pass of the expectations by a new model stands while one goes on: the model it scores by, since when it goes, how many items it scored and changed, the sums of the average work counted so far |
| `held_out` | the prediction of every graded work by a model that had not seen it |
| `held_out_explained` | what a model that had not seen a graded work says of it — score, where the grade stands, what moves it — worked out in the queue once the work is opened, gone with every training and every word on the work; when a page last asked for it (`asked_at`) and when it was worked out (`explained_at`), waiting between the two (`explaining_waits`): what the work of the site takes, the one asked last first |
| `comparison` | the comparison of the plugins of a kind last started on the page of the models — the scorers of the grades or of interest, the plugins of the pairs of works or of authors, the methods of a site's field, the ways a site's fandom is read — of what it compares (the site and the field, or nothing), as the page shows it (its JSON of the API), written after every plugin measured: the last measuring outlives a restart (#75); of the methods of a site's field, when the user asked for it (`asked_at`) and when it was compared (`compared_at`), waiting between the two (`comparing_waits`): what the work of the site compares, the one asked longest ago first |
| `fandom_likeness` | the likeness of the names of the sites' fandoms learnt of the user's word on the universes: a weight of every dimension of their vectors, of how many universes it was learnt, how many of the pairs of the universes held out it put in the user's order beside the encoder's own, and the changes of no word of the user's counted since (learnt again at a hundredth of the universes); kept in the model database of the first content type of universes |
| `model_auto_changes` | automatic changes counted toward the one percent threshold for grades (`grades`) or a site's field models (`fields:<source>`). A source request dates `changed_at`. A regrouping or reaching the threshold also dates `works_changed_at` for the shared training set. `fitted_at` records the last completed pass. A later request remains pending in `fitting_waits`. |
| `mark_likeness` | how every work is alike what the user marked |
| `mark_likeness_strength` | every work's strength of likeness to every mark |
| `mark_likeness_axes` | a work's four axes of likeness to the marks |
| `facet_suggester` | a field's fitted state, values, scoring weights, calibration, cutoff and fit report. `inputs_at` records the start of the last completed read, `answered_at` the last answer or withdrawal, and `output_at` the input date of the last pass that changed the model or cutoff. Later fields use `output_at` to resume the chain. A manual fit waits between `anew_asked_at` and `anew_fitted_at` (`anew_waits`). |
| `search_score` | the reranker's score of a work for a line searched |
| `search_query_shift` | the closeness of a line and a passage by meaning corrected by the user's judgments: q·p + (q·a)(b·p), the two vectors of weights of the dimensions of the text encoder's vectors; the line's vector moved by it before it is searched |
| `search_fit` | how the search last learnt of the user's judgments, as every model is told: when, how long, of how many lines judged, how the order learnt ranks the lines it never saw (`held_out`, mean NDCG) beside the reranker's own (`reranked`), and the measure of every line whole as the window of the search's quality shows it (`quality`, JSON) — measured in the queue, read as kept |
| `search_weight` | the order of what a search finds learnt of the user's judgments: of every feature a work is found by — how close by meaning, how its words matched, the reranker's score — its weight on its own scale |
| `work_size_model` | the model of how many words a site item has to a character, in one row: its weight of every feature — the site, the item's tags, languages and normalized authors as the index of the list holds them — by the feature's name, how every site counts the characters of our texts' classes, and the variances the next fitting begins at, packed (`content`), with when it was fitted, of what was there then (`fitted_at`), and when examples it learns of last came (`examples_at`: a document the index of the list wrote of an item giving one, the authors' manners, the tags bound anew); fitted again in the queue while they came after it; the other of an item's two sizes is worked out of it where it is read |
| `author_listing` | every normalized author of works as the last search of the authors' duplicates read them: how many works they have, whether several authors of the sites are merged into them, whether they are bound to an entry, and their names on the sites and of their entries, lowercase — what the tab of all the authors chooses its page of |

The diagram is made of the migrations by `SchemaDocsTest`: change it with them.

```mermaid
erDiagram
    author_listing {
        BIGINT author PK
        INTEGER works
        BOOLEAN merged
        BOOLEAN catalogued
        VARCHAR names
    }
    average_work {
        INTEGER id PK
        INTEGER format
        VARCHAR basis
        TIMESTAMPTZ counted_at
        BLOB average
    }
    comparison {
        VARCHAR kind PK
        VARCHAR of_what PK
        CLOB shown
        TIMESTAMPTZ asked_at "null"
        TIMESTAMPTZ compared_at "null"
        TIMESTAMPTZ comparing_waits "null"
    }
    facet_suggester {
        VARCHAR source PK
        VARCHAR facet PK
        VARCHAR suggester
        TIMESTAMPTZ fitted_at
        BLOB content
        BIGINT basis
        CLOB report "null"
        BIGINT fit_millis "null"
        INTEGER items "null"
        INTEGER value_count "null"
        CLOB value_keys "null"
        BLOB scoring "null"
        BLOB calibration "null"
        TIMESTAMPTZ inputs_at "null"
        TIMESTAMPTZ answered_at "null"
        TIMESTAMPTZ anew_asked_at "null"
        TIMESTAMPTZ anew_fitted_at "null"
        TIMESTAMPTZ anew_waits "null"
        TIMESTAMPTZ output_at "null"
    }
    fandom_likeness {
        BIGINT id PK
        TIMESTAMPTZ fitted_at
        INTEGER pairs
        DOUBLE held_out "null"
        DOUBLE as_encoded "null"
        BLOB content
        INTEGER universes "null"
        INTEGER auto_changes
    }
    held_out {
        VARCHAR source PK
        BIGINT item_id PK
        DOUBLE score
    }
    held_out_explained {
        VARCHAR source PK
        BIGINT item_id PK
        DOUBLE score "null"
        DOUBLE grade_place "null"
        CLOB explanation "null"
        TIMESTAMPTZ asked_at "null"
        TIMESTAMPTZ explained_at "null"
        TIMESTAMPTZ explaining_waits "null"
    }
    mark_likeness {
        VARCHAR mark_kind PK
        TIMESTAMPTZ made_at
        BIGINT fingerprint
        BIGINT items
        BLOB calibration
    }
    mark_likeness_axes {
        VARCHAR mark_kind PK
        VARCHAR source PK
        BIGINT item_id PK
        VARBINARY axes
    }
    mark_likeness_strength {
        VARCHAR mark_kind PK
        VARCHAR source PK
        BIGINT item_id PK
        VARBINARY strength
    }
    model {
        INTEGER id PK
        VARCHAR scorer
        TIMESTAMPTZ trained_at
        CLOB meta
        BLOB weights
    }
    model_auto_changes {
        VARCHAR model PK
        INTEGER learnt "null"
        INTEGER changes
        TIMESTAMPTZ changed_at "null"
        TIMESTAMPTZ fitted_at "null"
        TIMESTAMPTZ fitting_waits "null"
        TIMESTAMPTZ works_changed_at "null"
    }
    score_sweep {
        INTEGER id PK
        TIMESTAMPTZ model_trained_at
        VARCHAR basis
        TIMESTAMPTZ began_at
        INTEGER scored
        INTEGER changed
        BLOB counted "null"
    }
    search_fit {
        BIGINT id PK
        TIMESTAMPTZ fitted_at
        BIGINT millis
        INTEGER lines
        DOUBLE held_out "null"
        DOUBLE reranked "null"
        CLOB quality
    }
    search_query_shift {
        VARCHAR encoder PK
        BLOB a
        BLOB b
        TIMESTAMPTZ fitted_at
    }
    search_score {
        VARCHAR reranker PK
        VARCHAR query PK
        VARCHAR source PK
        BIGINT item_id PK
        REAL score
        TIMESTAMPTZ read_at
    }
    search_weight {
        VARCHAR feature PK
        DOUBLE weight
        DOUBLE mean
        DOUBLE scale
        TIMESTAMPTZ fitted_at
    }
    work_size_model {
        TIMESTAMPTZ fitted_at
        BLOB content
        TIMESTAMPTZ examples_at "null"
    }
```
