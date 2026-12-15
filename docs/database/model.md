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
| `set_embedding` | the directions the sets of the works are embedded by |
| `fandom_likeness` | the likeness of the names of the sites' fandoms learnt of the user's word on the universes: a weight of every dimension of their vectors, of how many universes it was learnt, how many of the pairs of the universes held out it put in the user's order beside the encoder's own, and the changes of no word of the user's counted since (learnt again at a hundredth of the universes); kept in the model database of the first content type of universes |
| `model_auto_changes` | the changes of no word of the user's counted beside a model since it was fitted — the models of the grades (`grades`), of the fields of a source (`fields:<source>`): a chapter of a rated work, its texts' or sets' vectors, its pictures — with of how many works it learnt; fitted again at a hundredth of them, the count let go by the fitting that read it; of the fields of a source, when what they learn of last changed (`changed_at`) and when they were last fitted (`fitted_at`), the source waiting between the two (`fitting_waits`): the sources the refresh of the type's fields takes |
| `mark_likeness` | how every work is alike what the user marked |
| `mark_likeness_strength` | every work's strength of likeness to every mark |
| `mark_likeness_axes` | a work's four axes of likeness to the marks |
| `facet_suggester` | the fitted state of the suggester of a facet — the model the chances of a work's values are made by when the work is read, none of them kept — the values it chooses from, its scoring of them apart from their names (every value's coordinates and bias, read by a page in place of the dictionary), its calibration by the user's answers with the cutoff of the likely (`calibration`), and how it was fitted: the report of what it tried and chose, how long it took, how many works and values it learnt from; and the dates it is judged current by (#22): up to when it holds every input it reads (`inputs_at`, none of a model to be fitted again at the next pass) and when the user's word on the facet last changed (`answered_at`) — a pass over the source's facets reads nothing of a model current by them; when the user asked for it to be fitted anew, every setting tried again (`anew_asked_at`), and when it was (`anew_fitted_at`), waiting between the two (`anew_waits`) |
| `piece_projection` | the projection of the pieces' vectors learnt of the type's own chapters, of every encoder of pieces one: its rows — the leading directions of the head's vectors of a sample of pieces —, the cuts and the means of the codes of 2 bits a number, of how many pieces it was learnt, and its key, kept with every text whose pieces it made (`part.pieces`, `text_vector.pieces`): a new one makes them all anew
| `full_text_centre` | the centre of the windows' vectors of the type and its random rotation (`rotation`, its rows one after another; a centre of none, learnt before them, learnt anew), of every encoder of windows one: the mean of the windows the encoder makes of a sample of the type's chapters and texts searched by meaning, every window's full-text vector made of its vector less it, turned by the rotation, how many windows the type had as it was learnt (`corpus`) — learnt anew as a search reads twice as many —, its key kept with every text whose full-text vectors it made (`part.full_text`, `text_vector.full_text`): a new one makes them all anew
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
    full_text_centre {
        VARCHAR encoder PK
        VARCHAR centre_key
        TIMESTAMPTZ fitted_at
        BLOB centre
        INTEGER windows
        BLOB rotation "null"
        BIGINT corpus "null"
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
    }
    piece_projection {
        VARCHAR encoder PK
        VARCHAR projection_key
        TIMESTAMPTZ fitted_at
        INTEGER rows_count
        INTEGER width
        BLOB projection
        BLOB codebook
        INTEGER pieces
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
    set_embedding {
        VARCHAR kind PK
        BIGINT embedding_id
        VARCHAR encoder
        TIMESTAMPTZ fitted_at
        BLOB content
        INTEGER members "null"
    }
    work_size_model {
        TIMESTAMPTZ fitted_at
        BLOB content
        TIMESTAMPTZ examples_at "null"
    }
```
