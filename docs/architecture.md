# Architecture

recommend4me is a local recommender: it collects works (games, books…) from sites, the user
grades some of them, and a model trained on those grades puts every other work in order on the
user's own 0..10 scale. The application knows nothing of any particular site: every site, every
neural encoder, every way of turning vectors into scores and the search are plugins.

## Modules

| Module | What it is |
|---|---|
| `plugin-api` | The contract between the application and its plugins: interfaces and data types only. |
| `libs/matrix` | Off-heap float arrays, OpenBLAS products, the Vector API loops. Used by the core and by scorers. |
| `libs/optim` | L-BFGS in ask/tell form, shared by the scorers. |
| `libs/onnx` | ONNX Runtime sessions on the CPU or CUDA, shared by the encoder plugins. |
| `libs/plugin-check` | Binary compatibility checks for the installed plugins at startup. |
| `app` | The application: storage, background work, training, the HTTP API, the web interface, the plugin loader. |
| `frontend` | The web interface (React), built into the application's static resources. |
| `plugins/encoder-bge-m3` | Text encoder: bge-m3, the one used when its files are there; with the file of its ColBERT head, the vector of every piece of the windows of a text asked for too (`BgeM3Pieces`, docs/search.md), made when asked and kept nowhere. |
| `plugins/encoder-e5` | Text encoder: multilingual-e5-small, without bge-m3's files. |
| `plugins/encoder-siglip2` | Picture encoder: SigLIP2 NaFlex. |
| `plugins/reranker-bge` | Reranker: bge-reranker-v2-m3 reads two texts together: the line searched and every work found — a work by its windows among the first 1 000 nearest by meaning, else by its document (docs/search.md). The works found are put in the order of a weighed sum of what they were found by — the plugin's features (`SearchResult.features`) and the reranker's score — the weights learnt in the background from the user's "fits / doesn't fit" (`SearchLearning`, `SearchWeights`); the reranker's order till a line has both. Learnt of them too, the closeness of the line and a passage by meaning: q·p + (q·a)(b·p), the line's vector moved before it is searched (`QueryShift`). |
| `plugins/scorer-pairwise` | Pairwise logistic ranking (RankNet with a line), C chosen by cross-validation. |
| `plugins/scorer-knn` | k nearest rated neighbours by cosine — a baseline. |
| `plugins/scorer-fm` | Pairwise factorization machine: the line and every two features meeting through vectors of rank 8; C chosen by cross-validation. |
| `plugins/scorer-kernel` | Pairwise kernel ranking with the arc-cosine kernel (no width to choose); C chosen by cross-validation. |
| `plugins/scorer-boosting` | Gradient boosted trees on the pairwise logistic loss, Newton leaves; the number of trees chosen by cross-validation. |
| `plugins/search-lucene` | Search by words over one Lucene index per content type; by meaning the application's, the full-text vectors of every window read whole (`FullTextNearest`); where the line is said in a work shown is read of its pieces as the interface asks (`SearchPlaces`): how a search goes in docs/search.md. |
| `plugins/catalogue-wikidata` | The universes of fan fiction and their characters, from Wikidata. |
| `plugins/pair-logistic` | The search of the works of different sites that may be one work, or one series of works, on the card when there is one: led by a logistic model of a pair's features, one a kind, fitted on the user's answers on pairs; the chances shown are told by a scorer (`ScoredPairs`), as of the pairs of authors. |
| `plugins/cast-reading` | The ways the sites' lines of characters and pairings — split by each site's habit into names and pairings, a half structure with no guarantee — are given to the models of the characters and the pairings: the line whole as one vector (as from the first), every name a vector and the mean of them, every name and pairing a feature, the names found in the dictionary of the universes as the site's word on its characters, or all at once; one chosen for each such facet on the page of the models. |
| `plugins/suggester-bilinear` | The values a work should have — tags, universes, characters, pairings — by one model of every work and every value. |
| `plugins/suggester-knn` | The values a work should have by its nearest works fitted on, alike by its texts and pictures; the model kept is where every one lies and what it says of the values. |
| `plugins/suggester-bayes` | The values a work should have by naive Bayes over its other values; the model kept is the counts. |
| `plugins/source-aff` | adult-fanfiction.org, browser tracking and a work's chapters on request. |
| `plugins/source-ao3` | archiveofourown.org, browser tracking and a work's page on request. |
| `plugins/source-author-today` | author.today, browser tracking only. |
| `plugins/source-f95zone` | f95zone.to, adult games: the whole catalogue (the feed, then the thread page of every game), the updates, browser tracking and a game's thread page on request; a member's cookie in its settings shows the spoilers and the names of the tags. |
| `plugins/source-ficbook` | ficbook.net, browser tracking only. |
| `plugins/source-fanfics-me` | fanfics.me: the whole catalogue, updates, browser tracking and a work's page on request. |
| `plugins/source-ffn` | fanfiction.net, browser tracking only: the site answers no request but a browser's. |
| `plugins/source-molwe` | molwe.ru, browser tracking and a work's chapters on request. |
| `browser-extension` | The Firefox extension of the browser tracking mode. |

## Plugins at run time

The application is a distribution, not a fat jar: `lib/` holds the application and its libraries,
`plugins/<id>/` the jar of every plugin with the libraries it needs beyond the application's.
`Launcher` puts every jar of every plugin folder into one class loader above the application's —
one, so that two plugins sharing a library with native code (ONNX Runtime) load it once — and
starts Spring with it. A plugin is a Spring auto-configuration
(`META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`): its beans
implement the interfaces of `plugin-api`, and the application finds them by type.

Plugin folders: `<install>/plugins`, plus any listed in `recommend4me.plugin-dirs`.

Plugins implement extension points such as `Source`, `Scorer`, `FacetSuggester`, `SearchProvider` and
`PluginFeature`. They call the services the application supplies, including `SourceContext`, `ItemStore`,
`SearchContext`, `PluginWorks`, `PluginTags` and `PluginUniverses`. The application owns those implementations.

Before Spring opens the databases, the launcher checks the selected plugin JARs against the installed
API. It uses one worker per processor available to the JVM. It checks references to project classes,
fields and methods in the bytecode and looks for missing implementations of required public methods.
It does this without initializing the plugin classes. A failure names the JAR and the symbol to fix.
The user decides whether to proceed. Reflected calls, native code and changes in behaviour still need
integration tests.

The launcher records successful SHA-256 pairs in `data/plugin-checks.sha256`. Each pair identifies
the runtime contract (API, shared project libraries, checker and Java feature version) and one plugin
JAR. At startup the launcher hashes the files and checks only unseen pairs, even if a file was replaced
under its old name. A missing history causes a full check. Only JARs that passed are recorded, even
when the user allows a plugin to run despite an incompatibility.

The launcher serves a temporary page on the usual HTTP port before checking plugins. It uses the
loopback addresses and the networks and host names allowed in the personal configuration. The main
thread waits for an explicit decision on each unresolved incompatibility before opening Spring or any
database. The page accepts a same-origin POST with the current question's single-use token. During
startup the ordinary API returns 503. Tomcat takes over the port as its connectors start, after the
databases have opened. The browser then reloads its original address.

`data/plugin-decisions.properties` keeps the user's rules by plugin folder name. Permission to load
once lasts for this run only. Permission to load a plugin or all plugins persists until revoked in
Settings. Explicit exclusions take precedence. A version exclusion applies to the current JAR hash,
and exclusion until compatible clears on a successful check. Excluding a plugin removes its entire
folder and rebuilds the loader so a library supplied by another plugin can take its place. If a
permission prevents startup, rename the decisions file while the application is stopped to reset
the choices. The successful checks need no changes.

Each encoder supplies the expected file size of its ONNX graph, including external weights.
`recommend4me.onnx.unlocked-model-size` defaults to `16MB` (16 MiB). Only larger graphs take the shared
lock while opening a session, including a temporary CPU session. A request for an open session can run
while another graph loads. Concurrent requests for the same graph share its first load regardless of size.
The plugins' tests compare sizes with local model files when available and recorded sizes on CI.

## Content types and sources

A source belongs to a content type (`games`, `books`). Works of one type are graded on one scale
and ranked by one model, whichever site they came from: a book of author.today and a fanfic of
ficbook are compared with each other.

Every source has up to four modes:

- **scrape all** — the whole catalogue, resumable;
- **updates** — what is new since the last time;
- **browser tracking** — the pages the user opens in Firefox are sent by the extension and parsed;
  nothing is requested from the site by the application;
- **page** — one work's page downloaded by the application when the user asks for it (the
  "refresh" button of a work, or a work graded that is known by its card alone); no job, no crawl.

TWO FLAGS OF THE ACCESS TO A BOOK'S TEXT ARE EVERY SITE'S (owner, 2026-12-05), standard facets of
`books`: `paid` — the full text is given only to those who paid, a work sold or by subscription —
and `bought` — the user paid for it. A site of paid works declares them and fills them, of a free
work none; today author.today alone (`AuthorTodayAccess`: a card's line of access, the button of
buying on a work's page, and to the user logged in its "isPurchased" or the shelf of the bought).
Both are filters of the list, shown of a type one of whose sites declares them, the works of none of
them a line of the filter; `paid` is a fact of the work, read by the models of the grades and of
interest, `bought` is what the user did, read by no model (`FacetDef.feature`).

author.today and ficbook are never scraped whole. ficbook's catalogue was filled once, on
2026-11-17, from the dataset IlyaGusev/ficbook of Hugging Face (1.39 million works with the text of
every part, collected up to 2024) by a one-time import, not a part of the application (user,
2026-11-17: one-time work never becomes a part of the application). Of it, the authors and the
fandoms the dataset gave by their names alone are keyed `name:<name>` (`Ficbook.NAME_KEY`), which the
site's page replaces later. The source says so of its authors (`FacetDef.byName`): as soon as a page
gives an author's own key, the normalized author of the key of the same name is merged into it
(`NamedAuthors`, marked `NAME`), every work of the dump naming them one author's; a fandom is bound by
its name to the normalized fandom of the same name anyway, its key of no works let go as a twin
(`UnusedFandoms`).

A MILLION WORKS ARE ENCODED A PORTION AT A TIME. The queue runs urgent requests first and background
tasks in arrival order (owner, 2026-12-21). Automatic updates after edits and encoding share the same
background priority. Each further batch joins the back of the queue. For each source, `TextVectors`
takes a thousand items per turn by their dates (`SiteItemStage`, owner, 2026-12-16). Items whose texts
changed longest ago come first, then those never done or done before the current encoder. `PartVectors`
takes 200 chapters per turn, longest waiting first (owner, 2026-12-15). A chapter is due when its text
changed after its vectors were written or the current encoding was required since then
(`part.text_changed_at`, `part.encoded_at`).
Archive of Our Own has browser tracking and single pages, one request at a time, five seconds
apart, with "bot" in the user agent, as the site asks of anything automated.
After a manual refresh, the application keeps the full AO3 page for offline parsing if the parser read
the requested work. Pages saved by plugins go through the same script and token removal as browser captures.

fanfics.me asks no visitor to prove itself and publishes no dump of its data; its search of every
work is its catalogue: twenty cards a page, each with everything a work's header says but its text
(the authors, the fandoms, the characters and pairings by the ids of the site's encyclopedia, the
rating, the genres, the warnings and the events, the size, the status, the summary). The whole
scrape reads every page of it, a second apart, then what the genres, the warnings and the events
mean (the site's help, every fandom's encyclopedia) and what the fandoms are of; the updates read it
from the top down to the works known, then what the fandoms not described yet are of — by the
rating of the fandoms when there are many, else each by its own page. A work's own page and its text in the reader — the notes of its author, the chapters,
the comments — are read only as a single page, or by the browser; the text of a work rated NC-17
the site shows only to a reader logged in.

## Storage

The tables of every database, as diagrams: [docs/database](database/README.md).

H2, one file per level of data, under the data folder (`recommend4me.data-dir`: `data` of the
repository when run from it by `run.bat` or `:app:run`, else `%LOCALAPPDATA%\recommend4me` on
Windows, `~/.local/share/recommend4me` elsewhere):

```
app.mv.db                          settings
dictionaries.mv.db                 the user's dictionaries, every content type's: the normalized
                                   tags of every site (merged, named, linked, bound to entries,
                                   ignored) and the universes with their characters
preferences.mv.db                  the user's preferences, every content type's: the names given
                                   to universes and characters, the judgments of the search
sources/<source>/source.mv.db      what the site says: works, facets, numbers, texts, pictures,
                                   text parts, what the captured pages are — and their vectors, a
                                   compressed form of the same scrape
sources/<source>/parts/            the texts of the parts, the vectors of their windows,
                                   the full-text vectors of the windows of their texts and of the items' texts searched by
                                   meaning (docs/search.md); the reviews and their vectors; the HTML of
                                   the captured pages; outside the database
                                   (RocksDB, the texts compressed
                                   by zstd with a dictionary of their own, the vectors in blob
                                   files shared by thousands of parts, apart from their keys):
                                   tens of gigabytes of chapters, which an H2 file holds badly
sources/<source>/corrections.mv.db the user's corrections: tags added and removed, fields
                                   overridden, duplicates merged within the source and with
                                   the other sources of its type (kept by the smaller key)
sources/<source>/ratings.mv.db     the user's own data: grades, marks on pictures and reviews,
                                   words on matches, the user's own actions seen on the site
sources/<source>/images/           picture files
types/<type>/model.mv.db           the trained model, the predictions, the likeness to the marks,
                                   the directions of the set embeddings, the suggested tags — all
                                   recomputable
types/<type>/work_duplicates.duckdb
                                   the store of the search of the works' duplicates (DuckDB): its
                                   candidates, the models of the answers, how rare every value is
                                   — all recomputable, made anew empty as its tables change
types/<type>/authors_duplicates.duckdb
                                   the store of the search of the authors' duplicates (DuckDB):
                                   its pairs of authors — recomputable, made anew empty as its
                                   tables change
types/<type>/search-index/         the index of the search by words
types/<type>/list.duckdb           the index of the list of works (DuckDB): what the list is
                                   filtered, sorted, counted and paged by — all recomputable,
                                   made anew empty as its tables change
models/                            ONNX graphs of the encoders
backups/                           the settings, the dictionaries, the preferences, corrections
                                   and ratings, zipped on every start
```

Every file has its own connection pool and its own Flyway history. H2 does not join across
files, so whatever reads several of them reads each file once, in batch, only the columns it
needs, and puts the answer together in memory for that one operation.

THE LIST OF WORKS IS ASKED OF ITS INDEX ALONE (user, 2026-11-17): of a million works, the list put
together of every file at every request was minutes. A DuckDB file of every content type
(`worklist`: `ListIndex`, made by `worklist/store.sql`; of Lucene till 2026-11-22, owner: "work")
holds a row of every item (`item`) — the work it is of, a work of several items one row grouped
by it; its dates; and what changes of its work without it — graded, the prediction, the chance of
interest, their product — set in place, many rows by one `UPDATE … FROM` of a table of what is
pending — and, in the tables beside, keyed by the item, the values of every filter facet as the
user sees them (the site's, the models' kept, the user's word on top: `item_value`), the values the
models give it — kept here alone (`item_model`, `ListModelValues`) —, every number
(`item_number`), every text held whole and every vector of a text. Each page reads one snapshot.
`ListQuery` fetches one row beyond the limit to decide whether another page follows. It drops that row
before grouping. A separate request (`countItems`) uses the same filters to count site items before
grouping in its own snapshot. The index may change between requests. The count never drives pagination.
A text search already has the filtered matches and returns their number with each version of the page.
`ListWorks` resolves the linked works on that page alone. The first matching item sets the position,
the matching member with the lowest display rank supplies the card, and a search uses its best match.
The next offset advances by the items read, so the client can skip works seen on earlier pages (#166). It is written through one connection whose transaction stays open till a commit,
and read by the requests as last committed. When the user gives or takes back a grade or any of the
three marks of interest, an asynchronous listener (`ListUserMarks`) updates the work's items together
by key, even with computations paused. It reads the latest marks under the writer's lock and uses the
stored predictions to update the order and the graded and marked flags. It leaves the dates for the
usual indexing, so stages still see the change and an interrupted update is recovered.
The databases stay the truth. The queue writes the full documents (`ListIndexing`),
a work of every source, a second after something it holds changed, by the dates of the rows themselves
(owner, 2026-12-15: "there must be no tasks of several anchors"): an item keeps when its document was
written (`item.listed_at`) and waits since its change after it (`item.listing_waits`), ten thousand a
turn, the one waiting longest first, dated written once the index is committed. What is not the item's
own data asks its items to be written anew (`ListRelisting`): the user's word on a work — an answer, a
grade, a mark of interest, a regrouping — by the work's own dates (`normalized_work.listed_at`), a work
of every type; a change of the dictionaries by the journal of them (`dictionary_change.applied_at`),
a work of every type at once, the changes applied a week before gone. Nothing is named in the queue
but the items removed. Every row holds the date
every kind of data of its work last changed (`WorkDatum`), and the stages of the tasks over the works take
the works by them, each by the kinds it reads changed since it did the work (`StagePortions`, docs/computations.md, c).
The predictions of the works are kept in the index alone (`ListPredictions`), written in place by what
makes them where they change as the index keeps them, to three digits. The index has no format: one
current as of nought takes every item from the first, a row of what it holds anew alone written
with its stages as they were.

## Works, items and their data

An *item* is a work as one source knows it, keyed by the source's own id. What the model and the
interface read of it is generic:

- **facets** — categorical values: tags, engine, status, developer, fandom, genre, language…
  (`facet`, `value_key`), with display names in `facet_value`. The source declares its facets:
  label, whether they filter the list, whether the model reads them.
- **numbers** — likes, views, votes, chapters…, declared with how the model reads them.
- **texts** — overview, annotation, changelog…, declared with their search weight, whether the
  model reads their vector and under which block key (two book sources share `text:annotation`).
- **pictures** — position 0 the cover, then screenshots; each analysed by the picture encoder.
- **reviews** — other readers' opinions: f95zone reviews, author.today рецензии, ficbook and
  Archive of Our Own comments; each encoded whole.
- **parts** — the text of a book's chapters, cut into windows; a vector for every window.
- **series** — a site's cycle of works: the work's facet of the role SERIES names it (one a site:
  the first the site lists of the work), its own page — or a list of an author's series — tells its
  title, description, status, dates and works (`ItemSeriesStore.keepSeries`, kept in `series`), and
  a work's number in it is kept in `series_place`. Seeing a series' page makes the series and puts
  every work listed on it in it.

A source may keep tables of its own in its source database (its own Flyway history).

A **normalized series** (`series/TypeSeries`) is made on reading, never kept: the series of the
sites and the groups of works the user said to be one series (`series_group`) are one series with
every other one sharing a normalized work with them — a work is of one series — named by the
smallest key of a site's series ("ficbook/28510"). Its works go in the order every site's numbers
give by pairs (`SeriesOrder`). The answer "one series" on a pair of works puts both in one group;
"different" or the word taken back takes the user's works out, a site's series keeps its own. The
model reads every site's series and the normalized one as features.

## Corrections

The interface and the model read *effective* data: the source's, with the user's corrections on
top — tags added and removed, fields overridden. Merged items form a cluster: one card, one
grade; the cluster's members never fall into different folds of cross-validation and are never
paired with each other.

## The model

For every content type:

1. the training reads the works it learns of alone — the graded and those marked of interest, each
   with all its items (`EveryWork.training`): the vectors of their texts, pictures and sets, their
   facets, numbers and the grade of an earlier version — and what the average work of the type
   is, as the last sweep of the scores counted it (below);
2. the active scorer (`recommend4me.scorer.<type>` setting, the first available by default) is
   measured on 5-fold cross-validation over works for each of its candidate parameters and the
   one-standard-error choice is made;
3. the grades are placed on 0..10 from the out-of-fold scores (the ladder); the model of interest
   learns the user's three levels of interest by pairs as well, the items of one work held equal,
   and places its scores on 0..1 by its own ladder: not interesting 0, interesting 1, the neutral
   where its works stand (owner, 2026-12-14);
4. every item is scored by the sweep of the scores that the training begins; the explanation
   switches feature groups off one at a time.

THE TRAINING AND THE SCORING ARE TWO WORKS OF THE QUEUE (user, 2026-11-17): of the books' 1.4
million works one training that scored every work held the queue for an hour and a half. The
training (`Recommendations.retrain`, the work `train`, asked when the user's action asked) reads
the graded works alone and takes seconds; the average work it centres the vectors and the numbers
by is kept in the model database (`average_work`, `AverageWorkRepository`) — counted by a pass over
every work only when none is kept, or the encoders or the directions of the sets changed since
(`AverageWork.basis`). When training finishes, `WorkPredictions` schedules three background tasks per type.
`predictWorks` continues with the oldest computation date. `predictWorksByGrade` and
`predictWorksByInterest` restart from the highest previous predicted grade and model interest, respectively,
down to zero. Each takes up to 1,000 items. The latter two use the last score read before the batch wrote
its results as an inclusive upper bound. A new model clears these bounds even if a task is already waiting.
The queue stores each task's arbitrary text anchor separately from the date it was planned.

All three compute both predictions and share `work_predicting_done`. A completed row drops out of all
three selections, including ties at the bound. The chronological task also handles missing predictions,
later edits and works that were waiting for their fields. Only this task advances the stage's displayed date.
Each batch updates changed predictions in place (`ListPredictions`) and counts toward one average work — every
vector of an item as the scoring reads it, every work's features (`AverageCount`). Where the counting
stands — the model, the sums counted so far — is kept in the model database (`score_sweep`), so a
restart of the application goes on with it. At the end of the pass the average work counted is kept for the next
training.

Scorers implement `Scorer`; anything that maps a row of features to a number fits.

### The manner of a text

How a work is written, apart from what it is about, is read by the frequencies of its words
(`manner`), and every one's frequencies are its own (owner, 2026-12-01: no word fitted on every
text of a content type, nothing averaged over it). Of every site's item its own text is counted
and its 250 most frequent words kept (`WordTop.WORDS`; owner, 2026-12-07, of a thousand before:
summed of tops cut so, the first hundred words of a language's top stay the same, each share 1.6%
off on average): a word the 64-bit hash of its letters, no
dictionary, a word written with a capital more than half the times it is met in the text (a name)
left out, with the total of its words. The tops are of the sites' items, not of the normalized
works (owner, 2026-12-07): two versions of one work are two texts. They are kept by RocksDB in the
type's folder (`MannerTops`, `types/<type>/manners`) by the item's source and number
(`[source] 0 [item]`, `ItemTops`), with the language of its work as the index of the list holds it
— an item of a language not known yet has its top all the same, of no language; beside them, in a
family of their own, every word's count over the tops of a language's items, changed by RocksDB's
own addition as an item's top is, nothing read, and the language's own top made of them by the
queue (`LanguageTops`, `makeLanguageTops`). A top is counted again in the stage of the manners when
the item's chapters are dated as changed since the stage did it (`TakenWork.changed`), and kept
with the work's language now (`Manners`, `WorkManners`): what is made anew is told by dates, never
by a hash of what it was made of (owner, 2026-12-09). A work is read by the top of the
first of its items in the order it is shown by them that has one (`ItemTops.ofWorks`). A word is a
run of letters and no more: no forms of a word, no grammar. The tops kept before by the normalized
work were taken away and every item's counted by a migration of the dictionaries, every source's
texts read in one pass along the keys of its store (`V68__item_word_tops_made`); the tops of a
thousand words then kept were cut to 250 by another, the counts of the languages counted anew of
them (`V69__item_word_tops_cut`). An author's and a series' top keeps 250 words as well; a
language's, which every other is read against, a thousand (`LanguageTops.WORDS`).

The queue computes word statistics at three levels.

* `makeWorkManners` reads the dates of the chapter texts and of the effective language in the list
  (`item_chapter_texts_at`, `work_language_at`). After a list commit, `WorkChapterTextChangeEvent` or
  `WorkLanguageChangeEvent` schedules it. Both writers compare the language the reader actually sees,
  including corrections, model suggestions and the site's values. For a language change alone the task
  compares the first language in the list with the marker in the item's RocksDB record (`KeptTop.language`).
  If they agree, even after an edit was undone, it skips decoding the counts. Otherwise it transfers the
  saved counts between languages without reading the chapters. A chapter edit always checks the text.
* A change to word or character counts produces `WorkWordStatisticsChangeEvent` with the type, the
  distinct normalized work IDs for the batch and the event time. One listener resolves all the authors,
  including coauthors and authors on other editions. It dates their `normalized_author.work_words_at`
  and schedules `makeAuthorManners`. Each author has a single aggregate across content types.
* A second listener resolves the series of those works, sets `normalized_series.work_words_at` to the
  same time and schedules `makeSeriesManners` for that type. Both sums are independent of language.
  The language listener schedules `makeLanguageTops` on `LanguageWordCountsChangeEvent` when words
  enter or leave a language's totals, including when the marker alone changes.

A change in membership updates `works_at` and schedules the affected kind of group through
`AuthorWorksChangeEvent` or `SeriesWorksChangeEvent`. The queued tasks carry no work IDs. They select
up to 1,000 groups in `manner_waits` order when either input is newer than `manner_at`. They read one
stored top per normalized work and date the result as of the start of the batch, so a concurrent
change remains pending. A changed aggregate dates the members' `text_manners_at` for predictions.

Each model compares against its own `LanguageSnapshot` when reading features. A work's language
selects the reference top in that snapshot, so different models can use different tops for the same
language. The model reads three blocks of it (`TypeManners`), of the first hundred words of the top of the
work's language, in its order: the shift of the work's own top from the language's
(`manner:work`), of its normalized authors' (`manner:author`, of several their sum) and of its
normalized series' (`manner:series`) (`LanguageShifts`). A top is read within the language alone:
its words the language's top has weigh in it what they weigh in the language; a word of the
language it has not, which the language uses more than the least of those it has, is shifted down,
every such word by one shift, the first of them to that least; a word the language uses less is
not shifted. A work of no text of its own has its authors' and its series' all the same.

## Tags worked out

Authors tag their works carelessly or not at all, and write their pairings and characters as
they please. For every facet a source marks `suggest` (the tags of author.today and ficbook) or
`infer` (ficbook's pairings and main characters) the model gives the chance of every value a
work has, and of every value it lacks that it more likely has than not:

- every value of the site is shown — none is hidden — with the chance in brackets, marked when
  the work more likely has it not;
- of a `suggest` facet, a value the work lacks and more likely has is a suggestion to confirm;
- of an `infer` facet, such a value is the work's at once (marked as worked out): the site's
  line of the values (`FacetDef.original`, kept as a text) is shown above, and is what the model
  learns from beside the description, the chapters and the other tags.

The user says of any value that the work has it (✓) or has it not (✕): a correction, applied over
any chance, seen at once by the model, the filters and the search.

The work is the `FacetSuggester` plugin's (`suggester-bilinear`). It is handed every item of the
source — every input the model of the grades reads, each a block of its own (the title, the
description, the notes, the site's lines, the reviews as a set, the pictures), and the windows of
the chapters as a set, which the model of the grades does not read (owner, 2026-12-14: "the vectors
of the texts of the work's chapters must IN NO WAY influence the grade"; `SetKind.graded`) — its
manners do —, its values with the user's corrections, the values of its other facets, the site's
own among them — and every value with the vector of its name as a query. One model scores every
pair of a work and a value: σ((xA)·(zB + e) + b + w·p) — the work's inputs and the value's name
and groups carried to a few coordinates where they meet, the value's own coordinates and bias,
and the pair's own features (the site gives the value as an example, the common bias). How often
the work's texts name a character or two of them in one paragraph is NO FEATURE: no model reads the
search index, which the ranking of the works never waits for. The texts are counted of one work
when its candidates are asked for — "…" of the characters and the pairings offers the two likeliest
and the two the texts name most, three times at least. IT LEARNS OF THE USER'S WORD ALONE (owner,
2026-11-19: "the site's markup is the input, the user's markup the output"): of the works the user
answered on of the facet, by the weighted logistic loss over their pairs — a value the user said
the work has weighs 1, one the user said it has not 1, of a work said all named every other value
1, labelled nought; a value the user said nothing of nought. What the site gives a work, of the
facet or as its examples, and the drafts of the dictionary are inputs of its pairs, never labels:
the model learns of the user's answers how far the site is right. Every work is judged by a model
that did not learn from it (five folds by the work's id), so an answer on a work does not move
its own chances. The penalty is chosen by the held-out loss — the penalty of the least; gone on
from the state fitted last, the penalty chosen then stays unless another holds out better by more
than its standard error (not the strongest within it: refit after refit that climbed a step of ten,
ficbook's universes to λ = 1e38, every work scored alike, #152), the two beside it and the
strongest, whose model is all but the values' base rates, tried — a choice gone where every model
holds out worse than that walks back from it, one out of the grid has the grid tried again. No fitting holds
more than a portion of ten thousand works. A facet of no more works than a portion holds is
fitted over them whole (`bilinear-2`, the one version of the model since 2026-11-19): every
model's minimum searched by L-BFGS (`WholeSearch`, every penalty's folds in one product a step);
of author.today's tags a held-out loss of 0.0007 where the descent over portions held 0.002 at
its best, in a tenth of the time — from scratch at every refit, so that the same answers make the
same model: gone on from the last state, the search reached the minimum nearest it, and refits on
the same answers moved a character's chance by half (2026-12-07). A facet of more descends a portion at a time (Adam, every penalty's every fold in one product), walking the portions a few times — from
scratch once to see them (the input blocks are the portions' own: the value side has no work and
tells none), three to six to descend, once to score them by the model kept; gone on from the
state fitted last, twice and once, unless the works have a block its layout does not know. The
descent overshoots at the weak penalties (of the same tags 0.85 at λ = 1e-5), and the held-out
loss chooses a stronger one.

An input block holds the rows of the works that have it alone (`InputBlock`: the vectors and the
work of each row), as the products read them — of the 75 630 works of fanfics.me the notes are of
46, the cover of 10 217, and no row of zeros is multiplied. A reading of a portion of works (of a
catalogue, of a refit) puts its inputs on the card once, for every facet that reads them, and frees
them once the portion is done (`WorksRead`); there the suggester makes both products — the works'
coordinates and their scores — and chooses what every work is shown with
(`SuggestionScores.shown`, `features.cu`), bringing back the few chosen, never a row of every value.
Without a card the same is made in the main memory.

The facets the model works out — the kinds, the universes, the main and the secondary characters,
the pairings, the tags, the languages — are worked out IN A CHAIN, in the order of the schema: each
reads as its context the values the site and the user give of every other facet, and the values
the model gives of the facets before it — made in the same reading, of a pass over every work by
the models just fitted before it (`FacetChain.before`). A work's characters are those of
the universes given before them, its pairings pairs of the characters given before them. What the
models read of a universe's characters is the normalized characters alone (owner, 2026-12-14: "the model knows nothing
of the catalogue; it knows the normalized characters"): the universe's rows of `normalized_character_universe` not
ignored and every name of each in `normalized_character.names`, read by the universes' keys, every universe once for a
task (`CharactersRead.castOf`) — made at once by every write changing what a universe's characters are, its classes
and entries chosen, characters merged, names given (`UniverseCast`). The
fitting and the reading follow the same chain, so a facet is judged on what it was fitted on.

THE MODEL OF EACH FACET IS KEPT, in the model database: its fitted state, the values it chooses
from, and the model the works are scored by. THE CHANCES OF THE WORKS ARE NOT KEPT (user,
2026-10-15): whoever reads works — a page, a card, the extension, the search index, the training of
the grades — gets them made in memory at the reading, of those works alone, from their vectors and
values by the models kept, through the chain. Nothing waits for a refit.

THE CHANCES ARE CALIBRATED BY THE USER'S ANSWERS, AND THE CUTOFF OF THE LIKELY IS LEARNT (user,
2026-11-17), whatever suggester scored them (`Calibration`): every fitting's folds hand over the score
each gave the values the user answered on of the items it held out (`FittedSuggester.heldOut`).
Of them the facet's curve — the score against yes or no made monotone (`FacetCurve`: stretches
pooled while their share of yes or their chance breaks the order, so answers all no are one
stretch, not a stair a value's chance falls on by the place of its score) —, over it the facet's
start: on the scale of the log-odds its shift and weight of the site's giving the work the
value or its line naming it, the curve's slope kept (`Answered.named`): the site's word is the first thing a chance is of,
the score ordering the values alike named or not — and, of every value of its own answers alone,
its slope and shift over the start and its weight of the site's naming it, drawn to the start by a
penalty of its own — the strongest whose loss its answers hold out is within a standard error of
the least —, with Jeffreys' prior (`ValueCalibrations`, `HeldOutFit`; owner, 2026-12-04, #152:
every value its own parameters, nothing of one value's answers moving another): a value of no
answer is the start, of answers its own. The cutoff is the highest chance at which the
answers wrongly shown are not fewer than those wrongly hidden — rather shown wrongly than hidden.
A chance made is the calibrated one, and whether it is likely is told with it (`Chance.likely`): the
suggester's choosing takes every value's cutoff of its score (`SuggestionScores.shown`), the values
given, the filters, the interface and the extension read that mark, no number of their own. A facet
learnt of no answer keeps the suggester's chances, likely above one half.

THE VALUES A WORK IS GIVEN ARE KEPT FOR THE FILTERS (user, 2026-11-17) — IN THE INDEX OF THE LIST
ALONE, NEVER IN A DATABASE (user, 2026-11-18): a filter of the list runs no model. THE MODELS AND THE
VALUES GO IN STAGES, BY TASKS OVER THE WORKS (owner, 2026-11-19, `docs/computations.md`): the pass of
a source's facets fits their models alone (and a calibrated facet's cutoff) and tells it
(`FieldModelFitEvent`). The regular tasks take the oldest work first (`NextWorks`), irrespective of
marks or grades (owner, 2026-12-15). They take up to 10,000 works per turn for model fields and 1,000
for manners and predictions. Once `TextVectors` (`encodeSiteItemTexts`) dates the vectors of the site's
text fields, `WorkFields` (`fillWorkFields`) compares the model values (`WorkModelValues`) with those in
the list documents and rewrites changed documents. `WorkPredictions` (`predictWorks`) then updates the
expected grade and interest. Training also starts the two descending prediction tasks above. The
two documents of the search by words are updated independently per site (`WorkTexts`). `indexSiteFields`
reads site fields changed since `site_indexed_at`. `indexChapterTexts` reads chapters changed since
`chapter_indexed_at`. Neither depends on answers, normalized dictionaries or list updates. When each stage was last done of an item is
kept in its document (`WorkStages`); a stage is done again of the documents done before what it
depends on changed. A document made anew of a changed work keeps its fields of before, every stage
of it to be done again, the vectors first (`WorkDocumentWriteEvent`).

Each commit that dates at least one work publishes `WorkFieldFillEvent` for predictions. Word statistics
run independently of field batches. A field commit schedules them only if the effective language changed. Each stage selects ready works by their own dates in DuckDB
(`StageDue`). A prediction run keeps its partial sums for the catalogue average while any work still
needs a prediction, including works waiting for earlier stages. A fully deferred field batch publishes
nothing. All four field events carry no data. Synchronous listeners get the content type from the running task.

Rewritten documents can also produce one empty event per applicable category.
`AnsweredWorkFieldFillEvent` covers works with field answers (`item.fields_set`). Any answer on a value or
a field marked complete counts, including automatic language detection and answers by AI agents. An explicit interest mark
of any level produces `InterestMarkedWorkFieldFillEvent` and a current grade produces `RatedWorkFieldFillEvent`.
Only the latter two request the joint grade and interest training, once per field task run. A prediction alone gives no
training label. Training reads the values already stored in the list (`CatalogueReader.gradedWorks`).
The vectors of the site's text fields — of the texts the models read (`TextDef.block`), and those searched by meaning,
not the title (V65) — are kept a byte a number (`ByteVectors`: the vector's scale in half precision, then every number a signed
byte of it; V54, owner, 2026-12-05: ficbook's 3.8 million vectors took 7.5 GB in half precision) and read in half
precision as the passes lay their inputs out (`TextVectorRepository.halvesOf`); so are the vectors of the short texts
(`PhraseVectorRepository`, V55) and of the values' names (`ValueNameRepository`, V56). The sites' lines of pairings and
characters have none: the facets of the characters and the pairings tell the same (owner, 2026-12-05; their vectors
dropped by V53, of every text a source encodes no more). The vectors of the short texts and of the values' names an
encoder no longer in use made are dropped by the background (`OtherEncoderVectors`, `dropOtherEncoderVectors`): a source
keeping some, found by the index of their encoders, at the start and as its texts are encoded (owner, 2026-12-05:
f95zone's million of multilingual-e5-small, 777 MB, nothing read since bge-m3 took its place).
The reviews and their vectors are kept outside the source's database, in the store of its parts beside the texts and
their vectors (`ReviewStore` of `PartStore`, RocksDB, V58 and V60; owner, 2026-12-05): the reviews in a family of their
own by the work and the review, the texts compressed by the store, the vectors in another by the encoder, the work and the review — every review's vector its own, told by the key of
the text it was made of, never shared with another review of the same words (`ReviewVectors`); how many reviews and how
many vectors of every encoder there are kept by the writes that change them.
THE INDEX OF THE SEARCH KNOWS NOTHING OF THE MODELS (user, 2026-11-18: "the refitting of the models and
the updating of the computed values must not lead to an update of the full-text search"): its
documents hold the texts and the values the site and the user give alone (`SearchDocuments`, of no
`models`); what a reader of a few documents reads — the reranker — is made with the models' values.

EVERY SUGGESTER KEEPS ITS MODEL, AND A WORK IS SCORED BY IT ALONE (user, 2026-11-12):
`FittedSuggester.model` is made of the task fitted on and kept; `FacetSuggester.scoring` of it and
of the works' own features is the one way to the chances of any work — of every work after a refit,
of one work on its page. Nothing scores on the task fitted on, and nothing reads the other works of
the source to score one: the bilinear model keeps the coordinates of the values; the nearest works
(`suggester-knn`) keep where every work fitted on lies (256 numbers in half precision) and what it
says of the values, a work asked scored by its nearest among them — the works chosen by their ids in
one walk, which sees every input block the portions have (the value side tells none), and placed in
a second, each projected of every block, nought of one it lacks; naive Bayes (`suggester-bayes`)
keeps its counts and what every work added to them. A work the model was fitted on is known by its
id and is not its own witness. The universes of author.today on the nearest works had a page of one
work read every work of the site — its inputs, then every facet after them — six times a page.

THE CHAIN READS, THEN COMPUTES WITH THE DATABASE REFUSED (user, 2026-11-12): the works of a pass are
read as it begins (`WorksRead`: their values, answers, drafts, the tags under others, their
inputs); of every facet its model, the dictionary's word on the values each work may have and the
works' lines of characters are read before it — what they are read of is the chances of the facets
before it — and its chances are made inside `DatabaseRefused.during`, where a connection asked for
fails at once (`InlineBlobs.acquire`), in the tests as on the user's machine. So are the chances
of every work after a refit. The age rating is a field of the chain as any other (owner,
2026-11-19): learnt of the user's answers, of the whole description of the work and the fields
before it, a work offered the steps its site lets it have alone (`AgeRatingVocabulary`).
The models of the facets of a type's sources are fitted again in the background, in the queue of the
computations, whenever anything they learn from changes — at once of the user's word; of no word of
the user's (a chapter, the texts' vectors, the names of a cast of a work the user answered on or
rated, a site's page of it written again) once such changes, counted beside the models
(`ModelAutoChanges`, `model_auto_changes`), come to a hundredth of the works they learnt of, and so
the models of the grades of the works' pictures, sets and manners (`WorkFeatureCounts`; owner,
2026-11-24: a chapter of a rated work read fitted every model again, and every work's fields and
expectation were made anew from the first): one work of the queue of the type, the
sources changed kept waiting in it, whole, NOTHING OF IT HOLDING MORE
THAN TEN THOUSAND WORKS (user, 2026-11-17: of ficbook's 1.39 million works a pass holding every work
was more than the memory of 12 GB). The works a facet learns of are read a portion at a time in the
order of their ids (`WorkPasses.forEachPortion`, `TaskPortions.MOST`). Each read is limited to one
portion by `WorkPasses.worksRead`. One field at a time, `FacetFitting` and `FacetPass` walk the works
in the following stages.
- For a field with training items, `FacetChain.preload` reads the preceding models in order and
  prepares their scoring functions with the database refused. All portion workers receive these
  prepared models. They read the shared lines of characters and pairings once per portion.
- The first walk preloads the inputs and counts the value side (`ValueCount`) — the
  values the works have or were answered of, the keys of their context and how many works have each
  (a key of one work alone no column), the pairs of characters the works may have, the texts of
  their lines read, the fingerprints of the works, streamed in the order of their ids whatever the
  portions (`WorksPrint`). The value side (`ValueSide`): those values and every one the dictionary
  knows, their names, groups and texts, the columns of the context, the basis of the facet — of the
  values. While the models process one group of portions, two readers prepare the next group's
  site fields, answers, drafts, work memberships, marks and dates. Each portion keeps its ordered
  packed text rows, pictures and sets (`PreloadedInputs`). The signed bytes and scales of a text
  block occupy one contiguous native allocation (`PackedRows`) for direct transfer to the card.
- Before fitting, `FacetPass.prepared` translates each portion's labels to the shared columns.
  Each `FittingPortion` carries its own inputs through fitting and calibration (owner, 2026-12-19).
  The next field or task starts with a fresh read. `InputsAhead` prepares up to two portions while
  the model consumes the previous ones in order. The active half-precision text matrices and card
  allocations are released after use. The database is refused while preparing these matrices.
- as often as its suggester's fitting needs, of the same value side (`FacetPortions`), unless the
  model kept was fitted on the same basis; the calibration of what the folds said of the works the
  user answered on, by their ids. Calibration matches scores to the ordered, preloaded rows by
  item id, including scores returned out of order. It uses the answers in those rows directly.
- of a calibrated facet, once to make the chances of the works rated and answered on by the model
  kept (`FacetScoring`) — of those answered on, of the tasks made — : the chances of the values open
  to the model counted into a bounded histogram, of which the facet's cutoff is worked out for the
  next pass (`OpenChances`).
The walk of the works' values and the one making the tasks read and make three portions side by side, each on a
thread of its own (`Background.sideBySide`), within the one work of the queue fitting the model, and hand them on in
their order (owner, 2026-12-12); what reads whole is read once on the work's own thread before them.
The walks over the tasks made — the suggester's fitting, the chances — read the inputs of the next portion and put
them on the card while the walk works on this one (`FacetPass.eachWithInputs`).
The context of a facet is read of the values the facets before it gave: the chain before it is made
of every portion by the walk of the works' values, packed (`ChancesBefore`) — of every work the
values given and, of a facet of one value, the likeliest, a chance in 16 bits — and handed with its
portion to the walk that makes the tasks, which lets it go (owner, 2026-12-12: of ficbook's languages
the chain made anew at each of five walks over 1.37 million works was two thirds of 20 minutes).

Of a work's chances those shown are made — of the values it has, rejected, given as examples, more
likely than not, and the few likeliest others offered — not every character of a work's universes.
The user choosing among every value a work may have (the candidates) gets every one at the asking.

## The normalized tags

The application's layer of tags ("Теги") is of normalized tags, one dictionary of every site of
every content type — a tag of a site of games and one of a site of books may be one — kept in the
dictionaries: a normalized tag is an id and the name the user gave it, if any (`normalized_tag`);
every tag of every site — its source and the site's own key of it — is bound to exactly one
(`site_tag`, keyed by the two). A work's values of the layer are the ids, written out. A site's tag
seen first is bound to the normalized tag the same site's tags of its name are bound to, any case,
when there is exactly one such, else to a new normalized tag of its own (`TagNormalization`, as the
works are captured). The tags of different sites mean different things till the user merges them:
"Angst" of one site and of another are two tags, offered to be merged by their likeness.

A normalized tag the user says keeps its works out of the library (`normalized_tag.keeps_out`, the
ban button on its page, asked to be confirmed with how many works go) keeps out every work any site
tags with it or with a tag under it, of every site by one path: the core's store of a source's writes
(`KeptOutItems`) removes the work the moment its site's tags are written and one of them is bound to
such a tag, and keeps none of its writes after; the tag said so, the works of it kept already are
removed in the background (`KeptOutWorks`), with everything of them. Of the sites' own tags alone: a
tag the user or the model gave a work keeps nothing out.

Tags that mean one thing under other names — "Angst" of Archive of Our Own and "Ангст" of ficbook —
are merged by the user on the screen of the tags; the application only offers the tags alike by
the meaning of their names (the sites' tags' names encoded as the search encodes short texts, a
tag the mean of its sites' tags' directions, alike by the cosine), of one site or of another, and
the user may say two tags are different (`normalized_tag_distinct`). Merging is binding: the
sites' tags of one normalized tag are bound to the other, the user's answers on it become answers
on the other — the newest standing of a work answered on both — its links go with it, and it is
gone. A site's tag taken out is bound to a new normalized tag of its own; the answers stay with the
tag they were given on.

The graph is of normalized tags, in a table of its own (`normalized_tag_parent`), and a tag may
have several parents: a work with the child has every parent — shown on its card as given by the
child — and a work the user said has not a parent has not its children either, which are then not
shown; the "has not" of a tag above wins over a "has" of one under it. The model of the grades
reads the works' tags so, and the suggester of the tags learns from the answers so
(`TagHierarchy`). No tag is put under one of its own descendants. On a tag's page every alike tag,
and every tag the user said something of to it, has four words to press and press again: the same
tag (merged), a tag under it, a tag above it, a different one; every site's tag bound to it is a
row of its own, merged, unpressed to take it out.

On an AO3 tag page, “No Fandom” means the tag has no universe of its own. The AO3 parser omits
that parent from the tag's fandoms. Other parents, the fandoms listed on works and manual assignments
stay intact. Migration V115 removes existing AO3 “No Fandom” rows from `site_tag_fandom`.

`SiteTagWords` applies each synonym or parent reported by a site in its own transaction. A conflict
with the tag hierarchy or its universes rolls back that relation. The queue logs the refused pair,
continues with the rest and marks the site's statement as processed. Other failures still fail the
batch. The same conflict in a manual edit returns HTTP 400.

A tag is shown by the name the user gave it; else by the label of the entries of the catalogues the
user bound it to, in the user's first language one of them has it in, of the one bound first; else
by its sites' tags' name most used by the works the user liked (graded above the middle of the
scale), by the works graded, by all its works; else by the first by the alphabet.

The user binds a tag to entries of a catalogue of tags (`TagCatalogue`; `catalogue-wikidata`) —
"Quidditch" to Q305561 — found by a name, a Q-id or the entry's page; the tag's names are offered to
search by, and a tag bound to none is searched for by its name as it opens — what is found is only
offered. The tag is named in the user's language, and the entries' labels and aliases of every
language find it. A tag may be bound to several entries and an entry to several tags. The binding
is the user's word, kept with the merges in the dictionaries (`normalized_tag_entry`); the entries' texts as the catalogue gave them when bound (`tag_entry`). A
tag merged into another gives it its entries.

What a tag means is what its sites' tags' own pages say (`ItemStore.describeFacetValues`, kept in
the source's `facet_value_description`: ficbook's page of a tag), then what the descriptions of its
entries say — each shown with who says it.

What an entry is a kind of (`TagCatalogue.above`: Wikidata's P279 "subclass of" and P1074
"fictional analog of", never P31) is read up from every entry bound, five levels, when it is bound
and once on start for a binding made before; kept in `tag_entry_above`, the entries met on the way
in `tag_entry` with their names. A tag's card offers another tag above it when one of its entries
is a kind of the other's, and under it the other way round, with the way up — "минет → половой
акт" — unless the two are related already; only the user puts one under another. "Update from the
catalogue" on the card reads its entries and every level above them again, what was kept shown
meanwhile.

Under the list of tags the screen shows the offers of the tags' graph (`HierarchyOffers`),
read apart and again by its own button: a tag under another as above; two tags bound to one entry
merged; a new tag of an entry no tag is bound to, above the tags that meet there first — of the
entries both of two tags are a kind of, the nearest to the farther of the two; where a tag is bound
there already, that tag is offered instead. Each says how many graded works it changes — of a link
the child's graded works without the parent, which get it, and the ones said to have not the parent,
which have not the child either; of a merge, the smaller tag's; of a new tag, all of its tags'. The
nearest in the catalogue come first — "oral sex" right above two tags before "process" three levels
up — and of those alike near, the ones changing most.

The names are worked out again a few seconds after the works or
their grades change and kept with the tags' statistics in the dictionaries (`tag_stat.calculated_name`):
made of the rest, not the user's word. Every source reads them from there, as the universes' names
are read from their dictionary, never from a copy of its own. The names the user gives the universes
and the characters are the user's preferences (`preferences.mv.db`, `catalogue_entity_rename`).

## Universes

A content type may have universes (`ContentType.universes`: books) — works may be fan fiction of
someone else's world. A UNIVERSE IS A NORMALIZED FANDOM, as a normalized tag is a tag
(`universe/FandomRepository`, the dictionaries' `fandom`): every fandom of every site — the site's
own key of it, ficbook's "books/rouling_dzhoan___garri_potter", fanfics.me's "2", AO3's tag — is
bound to exactly one universe (`fandom_site`). A site's fandom seen first is bound to the universe
the sites' fandoms of its name are bound to, any case, when there is exactly one such, else to a
new universe of its own (`FandomNormalization`, as the works are captured and on start). From then
on the user binds them: merges two universes that are one (their sites' fandoms, entries, links and
the user's answers on the works go to the one kept, the newest answer standing of a work answered on
both), takes a site's fandom out to a universe of its own — or puts it down, to a universe of its own
under the one it leaves (a part of a franchise) — puts one under another — a work of the
child is of the parent too — tells two apart, names one. The screen of the universes offers the
universes alike one by the meaning of their sites' fandoms' names (the names encoded as the search
encodes short texts, kept by their sources, made in the background: `FandomVectors`, of the names and descriptions
changed after they were last encoded, `facet_value.name_encoding_waits` and `facet_value_description.encoding_waits`) and those bound
to the same entry; it merges nothing by itself. The likeness of two names is learnt of the user's
word on the universes (`FandomLikeness`, `fandom_likeness`): a weight of every dimension of the
names' vectors, so that two names of one universe — the sites' fandoms the user bound together —
and of a universe and one under or above it are nearer than a name of another, the names of two
universes said different the farthest; learnt again in the queue after every word, and told how
right it is on the universes held out of it beside the encoder's own. What changes it by no word of
the user's — the names of the sites' fandoms encoded, a synonym or a parent a site tells of its
fandom — is counted beside it (`fandom_likeness.auto_changes`), and learnt again once it comes to a
hundredth of the universes it was learnt of. The page of the models shows it as a model of the type
that keeps the universes (`FandomLikenessStates`): learnt again when the user asks, and the ways a
site's fandom is read compared when the user asks (`FandomWayComparisons`, `FandomRetrieval`: the
name alone, the description a synonym, the description added to the name — how well each finds the
universes as the user made them, a minute and more of the card), the universes alike one found by
the way the user chooses there (`FandomWays`). A site's description of its
fandom is a synonym of the name: one more name of the universe. The names' and the descriptions'
vectors are read as they are kept — half precision, into one block off the heap (`FandomRows`) —,
the pairs laid out flat by their anchor (`NamePairs`), and the learning runs on the card by kernels
of its own (`FandomLikenessOnCard`, `likeness.cu`): sent once, every step there, the weights alone
brought back — 2.3 million pairs, 100 steps, in a tenth of a second; on the processor where there is
no card (`FandomLikenessDescent`), alike within the last digits. Every site's fandom on it, on the card and among the
alike, stands with what its site says it is of — the source's `facet_value_description` of the
fandom: ficbook's heading of a fandom's page, "Rowling Joanne «Harry Potter» / Серия книг, 1997 -
2007"; fanfics.me's line under a fandom's name, on its pages and in the rating of the fandoms. A
fandom not read of yet is asked of the browser when its universe is opened (`Source.describing`), as
a tag is; AO3 says nothing of its fandoms but their names.

A universe is shown by the name the user gave it; else by the name of the first entry of a catalogue
it is bound to; else by the name of its sites' fandom of the most works (`fandom.calculated_name`,
worked out again as the fandoms are bound and the user's words change them).

A universe may be bound to entries of a catalogue (`UniverseCatalogue`; `catalogue-wikidata`;
`fandom_entry`): a Wikidata item — a franchise, a series, a work — kept as the catalogue gave it
(`universe`), with every name and alias in the user's languages (`recommend4me.languages`). The
characters of its entries — whatever the catalogue says is in it or in its parts, the way the fans
write them among them — are read and given to its works only when the user said so of the universe
(`fandom.characters`, "read the characters"): on for the 28 universes bound to their entries before
the fandoms were normalized, off for every universe made since of a site's fandom. An entry made a
universe by the search of the catalogue has its characters read. The catalogue is asked only when
the user asks — a search by the button with the variants shown, an entry bound, a universe's
characters turned on or read again from the universes screen or a site's page — and what it
answered is kept. An entry bound to no universe any more leaves the dictionary with its characters, the user's
answers on those of them no other entry has and on their pairings, its choices and the names given them — only as the
user confirms it, told first how much goes (`EntryRemoval`, #38): the database deletes nothing of the universes by
itself, the code deletes each table by its keys.

A work of a site with fandoms has the universe of every fandom its site gives it, and every universe
above it, as a draft (`LayerDrafting`): a value the work has, nothing to confirm; the user's answer on
the work — the site's fandom wrong, one it forgot — stands over it. A work its site says is of no
universe (the fandom "originals") has none of its fandoms. A source without fandoms (author.today)
has its works' universes offered by the model, to be confirmed, as before.

Every work of the type has five facets of the application's own beside the source's
(`UniverseFacets`), their values kept as the user's corrections and worked out by the model as
any facet's:

- `kind` — fan fiction, realism (our world as it is), an alternative history or an original
  work, the last three of no universe: the site's when it says (ficbook and fanfics.me by the
  fandom "originals" — `SourceSchema.kindFrom`, shown above; author.today by its genre "Фанфик", one of
  the site's tags), suggested otherwise;
- `universe` — the universes the work is fan fiction of, one or several: of its sites' fandoms
  (drafts, above), suggested from its tags and texts to a work not known to be original, to be
  confirmed — among the universes works were named with alone: a universe of the dictionary no work
  was named with is not guessed, nor are the names a universe goes by learnt from (owner, 2026-12-01);
- `characters` — its main characters: of the characters of its universes — confirmed, or given
  by the model more likely than not and not rejected, none but the confirmed once the user said
  there are no others — and the original characters (ОЖП, ОМП), every name of a character held against the line the site writes
  them in (`SourceSchema.universeLine`, shown above), the tags, the description and the chapters;
- `secondary-characters` — its secondary characters, worked out and learnt as the main ones. Of either
  kind the model guesses among the characters works were named with alone, as of the universes: a
  character of the dictionary no work was named with is not guessed, nor are the names a character
  goes by learnt from (owner, 2026-12-01) — it is offered as the work's texts name it ("…") or drafted;
- `pairings` — pairs of the work's main characters, one whatever their order.

A character is a work's main one or its secondary one, never both (`UniverseFacet.leftOut`): what
the work has of one facet is not given, offered or shown — even crossed out — in the other. The
user's word comes first: a character said to be secondary leaves the main ones, and one said to
be either is taken from the other answer. Of the model's word alone the main characters, worked
out first, come first. The original characters are many persons and may be in both.

The characters and the pairings are given to the work at once when more likely than not; the
site's own strings stay its facets as they are, for the model and as what the model reads. The
universes, the characters of either kind and the pairings can each be said to be all named: the
work keeps its own and is offered no other.

### One character in two entries

A catalogue may keep one character in two entries: Wikidata a hero and the person behind the mask,
a pseudonym and its bearer, said the same as each other (P460). The plugin tells of every character
the entries it is said the same as (`UniverseCharacter.sameAs`) and how much its entry is the real
name of the character (`realName`: Wikidata's label made of the item's own given and family names,
the family name whole, some given names left out or not, first, then a class of another name — a pseudonym, an alter ego — telling the other one, a class of a
secret identity, an item named at all). Two entries of an entry of the dictionary, each the other's
only such one there and both kept as characters, are one character (#158, `CharacterSameness`): the
one of the greater real name, or the one the user chose, is the character, the other merged into it
(`universe_character.main_id`, decided at every reading of the universe and at the user's word); of
equal ones the user decides on the universe's screen, and may part any pair. An entry merged into
another is that one wherever a work's characters are read: the entries are bound to one normalized
character (`character_entry`), and the answers, the marks and the pairings given on the merged one
move to it in the same transaction (`CharacterAnswersMerge`), told to the plugins that keep characters
by its number (`CharacterMergeEvent`). Parted again, the entry is a character of its own anew.

A version of a character is that character too (owner, 2026-12-10): the character of a film or a series, an item of
Wikidata of its own based on (P144) the character of the original work — Gwen Stacy of the films of the comics' Gwen
Stacy, Peter Maximoff of the X-Men films of Quicksilver. "Based on" alone is no version: Bizarro, Power Girl and Ben
Reilly are characters of their own based on Superman, Supergirl and Spider-Man, Amalgam's Super-Soldier is Superman and
Captain America made one — read so and merged on 2026-12-10, they made Superman, Captain America, Bizarro and sixteen
more one character, the answers moved (`V89__character_versions_parted` parted them again of the backup taken before).
The plugin tells of a character the one entry it is a version of (`UniverseCharacter.versionOf`, kept as
`universe_character.version_of`): based on that one alone, a character of a film, a series, an animation or a game and
none of print, its own label a name of that entry (`WikidataVersions`); when unsure, none. That entry kept as a
character among the entries of the universes of the dictionary the entry is bound to — of the entry itself or of another
one, one universe per franchise — and itself a version of none is its original (`original_id`; never a chain), shown on
the universe's screen. The version is merged into its original unless the user says they are two
(`universe_character_choice.original_id`), by the relation of the characters below — both kept, the version's answers
its own, read as the original's; parted again when the user says they are two or merges it elsewhere. It is decided as
the universe's characters are read, as the user's words change, and as an entry is bound to a universe or taken off it,
for every entry of its universes (`CharacterSameness.decide`); the versions kept before the relation were merged as
their universes were read anew after `V91__character_versions_merged`.

### A character merged into another, both kept

Two characters the user — or an AI agent, by the same API (`PUT /api/characters/relation`) — says are one are one by a
relation, not by a merge of their data (owner, 2026-12-10): the character merged keeps its number, its entries and the
answers given on it, marked as merged into its main one (`normalized_character.merged_into`, `CharacterMerging`). Never
a chain: merged into one merged into another, it is merged into that other; the characters merged into it go with it.
Parted (`DELETE /api/characters/relation`), it is exactly what it was. Whatever reads the works' characters reads it as
its main one, by the keys it reads, in batch (`CharacterMains`): the answers of the works (`CorrectionRepository.
seenFacets` — of a work answered on both the newest answer standing; a pairing of a character and its own main one
none), the answers and the words "not clear" found by a value (`ValueAnswers.facetsWith`, `ofFacet`,
`UnknownRepository.ofValue`, `ofFacet`: a main character's own with those of the characters merged into it, read as
its) — so the page of a pairing and the list of the pairings (`Pairings`) and the marking by a value (`Marking`: the
value asked read as the main one's, its cards, its works and the words written on it) show a pairing of the main ones
once and a pairing of a character with its own main one as none —, the marks of the characters
(`CharacterMarks.ofMains`), the characters the agents' statements draft
(`DraftDictionary.charactersStating`) and the entries of the universes (`UniverseEntries.ofUniverses`: an entry of a
character merged is the main one's value, shown as the main one's entry of the same universe, its names folded in). So
the models learn a work answered on it as having the main one, a pairing of it as the pairing of the main one, and the
screen of a work, the extension and the list show the main one — its chip's title naming the characters merged into
it, each parted again from the chip's menu, as from the universe's screen. An answer on the main character of a work
answered on one merged into it takes the place of that answer. What is merged or parted is told
(`CharacterRelationChangeEvent`): every source of the universes refitted, the index of the list written anew. A pair
of one character (P460, above) is one normalized character still, its answers moved: what a plugin keeps of a character
(`CharacterMergeEvent`) follows it.

### Statements of the catalogue and drafts

A source plugin names the catalogue's statements it wants of the universes and their characters
(`Source.catalogueProperties`: Archive of Our Own asks Wikidata for P8419, the entity's tag on
AO3). They are asked with every universe added or refreshed — of the universe, of the works,
series and franchises within it, and of every character — and kept in the dictionary
(`universe_property`, `universe_character_property`); a universe asked for other statements than
the plugins want now is asked again on start.

From them a source drafts values of the layer (`Source.draft`): AO3 matches its fandoms to
universes and the names of its relationship tags ("A/B", "A & B") to characters by the tag, a
romantic pair of two matched characters to a pairing — an entry's statement finds the universes bound
to the entry; the application adds the universe of every drafted character the dictionary has in one
universe whose characters are read alone (`LayerDrafting`). A name matching
nothing, or several entries, drafts nothing. Every matched character is a main one: the user moves
it to the secondary ones.

The drafts are derived data, neither the site's nor the user's, and kept nowhere (2026-11-23): made
of the work's values on its sites and the dictionary where the work is read — its card, a portion of
the models' pass, the writing of its document of the list — the dictionary read by the keys the works
have and the statements the source asks, never whole (`WorkDrafts`, `DraftDictionary`); the index of
the list holds what they made. A write that changes what a universe or a tag means to its works — a
binding, a merge, a universe put under another, an entry read anew — or binds a site's value anew
dates it in a journal (`dictionary_change`, `DictionaryChanges`), naming no work; a work of the queue
applies the changes waiting, the one waiting longest first, asking the documents holding one of their
values — found in the index itself (`ListDictionary`) — to be written anew, and the writing of the index
dates those whose drafts made otherwise so for the stages after it (`ListRelisting`).
A draft is a value the work has (`Chance.draftedFrom`): shown with
the site's value it came from instead of a chance, found by the search, read by the model as a
value of the work. The user's answers come first — a draft taken away stays taken away, whatever
it is made of again. The model does not learn from a draft the user has not confirmed: it is likely,
but no one's word — an input of the work, never a label (`SuggestionTask.draftWeight` nought).

## Languages of the interface

The web interface speaks English, Russian and Serbian (Latin script), through i18next and
react-i18next (`frontend/src/i18n`). The language is the one the user chose in the menu (kept in
the browser's local storage), else the first of the browser's languages the interface has, else
English. Numbers, dates and durations are formatted in it (`i18n/format.ts`).

The words are split by the section of the application they belong to: every folder of the
frontend with words of its own keeps them beside its code, `<section>-i18n.<language>.json` —
`tag/tag-i18n.en.json`, `universe/universe-i18n.ru.json` — one i18next namespace a section; the
words every section shares are the namespace `common`, in `i18n/`. Keys are flat,
`"Component.purpose"`; a word of a count has a key of each plural form of its language
(`works_one`, `works_few`, `works_many`, `works_other`) and is asked with `{ count }`.

The keys are typed: the English files are the shape `t` is checked against (`i18n/i18next.d.ts`),
so a key that does not exist does not compile; and `i18n/resources.ts` checks every other language
against the English — the same keys, no more and no fewer, every word of a count in each plural
form of that language — so a translation missing or left over does not compile either. A new
section's files are registered there.

### The server sends keys, never words

The server words nothing for the user. Where the API has something to show that is not data, it
sends the key of its words — `labelKey`, `nameKey`, `messageKey`, a `Problem`'s `code` with its
`params` — and the interface translates it. A key is `"<namespace>:<key>"`, the key within the
namespace flat and without ":" (`I18nKeys` of the plugin API builds them):

- `standard` — the application's own words, every content type's alike. The web interface keeps
  them (`frontend/src/standard/standard-i18n.<language>.json`, typed as every section's) and lays
  them out for the browser extension too (`/i18n/standard/<language>.json`);
- a plugin's id — a source's (`ficbook`), a scorer's (`pairwise`), a catalogue's (`wikidata`) —
  the words of that plugin alone. The plugin carries them among its resources,
  `i18n/<id>.<language>.json`, and the application lays them out as they are,
  `/i18n/<id>/<language>.json`; the interfaces read the namespaces of the plugins they show. A
  plugin's test checks its files with the plugin API's fixture `Translations`: every language,
  exactly the same keys, and of a source every key it needs (`I18nKeys.requiredKeys`).

The keys of a plugin's namespace: `title`; of a facet, number, text, signal of its own (not a
standard one) `facet.<key>`, `number.<key>`, `text.<key>`, `signal.<key>`, a named value of a
signal `signal.<key>.value.<value>`; `facet.<key>.none` of a facet whose works without a value are a
line of the filter; `setting.<key>` and `setting.<key>.hint`; `reviews` and `parts` — what it calls
the reviews and the parts of a text it keeps; `job.<key>` — a message its jobs leave.

The keys of the standard namespace the server sends:

- `type.<type>.title`, `type.<type>.verb`, `type.<type>.grade.<1..5>` — of `books`, `games`;
- `facet.<key>` of every standard facet and of the application's layer — `author`, `status`,
  `tag`, `fandom`, `pairing`, `tags`, `kind`, `universe`, `characters`, `secondary-characters`,
  `pairings`, `paid`, `bought` — and `facet.<key>.value.<value>` of a standard value: `status` —
  `finished`, `in-progress`, `frozen`; `kind` — `fanfiction`, `realism`, `alternative-history`,
  `original`; `paid` and `bought` — `yes`;
- `number.<key>` of every standard number — `parts`, `words`, `likes`, `views`;
- `signal.<key>` and `signal.<key>.value.<value>` of every standard signal — `read` and `liked`
  of the value `yes`; `shelf` of `reading`, `saved`, `finished`, `disliked`, `purchased`;
- `character.oc-female`, `character.oc-male` — the original characters;
- `text.title` — the title among the texts the search and the model read; `part.untitled` — a
  chapter without a title, `{{n}}` its number;
- `model.previous` (the grade of the previous version), `model.source`, `model.pictures`,
  `model.reviews`, `model.cover`, `model.screens`, `model.screensOneByOne`,
  `model.reviewsOneByOne`, `model.likePictures`, `model.likeReviews` — the
  parts and blocks of the model's input;
- `error.<code>` — a request refused, its `params` named in the words: `noField` (field),
  `siteField` (field — the key of its label), `noValue`, `noSuchWork`, `joinTypes`, `joinSelf`,
  `badRange` (range), `noDownloads`, `siteSilent` (error), `refreshFailed`, `badGrade` (min, max),
  `badMark`, `badAnswer`, `noUniverses` (type), `notInCatalogue` (universe), `catalogueSilent`
  (error), `noSuchUniverse`, `noFandoms`, `universeSelf`, `universeAbove`, `universeBelow`,
  `universeThrough`, `noSiteTags`, `tagSelf`, `tagAbove`, `tagBelow`, `tagThrough`, `tagImplied` (tag),
  `markNotOfCharacters` (tag), `markOfNoCharacter`, `notInDictionary` (value), `seriesHolds`, `authorsOne`, `notUndoable`, `noSetting` (setting),
  `noScorer` (scorer), `accessRefused`, `noExtensionFolder`; what a request names and is not
  there, 404 (#65): `noSuchType`, `noSuchSource`, `noSuchItem`, `noSuchAuthor`, `noSuchSeries`,
  `noSuchTag`, `noSuchCatalogue`, `noSuchEntry`, `noSuchPicture`, `noSuchPart`, `noSuchReview`,
  `noSuchLanguage`, `noSuchDatabase`, `noSourceOfPage`. Every error is answered so, an RFC 9457
  problem with its `code` (`RefusalAnswers`): what Spring refuses itself and what the code did not
  find without naming it has the words of its status — `notFound`, `badRequest` —, whatever else
  failed `failed`, its stack in the log. What is not there yet — a comparison never made, a work
  of the queue neither to come nor done — is no error: 204, nothing.

What the model and the search read keeps one language, Russian, whatever the user reads — the
names of the standard values kept with the works (`StandardValue.modelName`), the original
characters — their texts are encoded once; the user is shown them by their keys. The data itself —
the works' texts, the sites' tags, the catalogue's names — is shown as it is.

A number every site of a content type tells alike is a standard number (`StandardNumber`): the
chapters of a book (`Books.PARTS`); of any type the likes — likes, kudos —, the views — views,
hits — and the words (`StandardNumbers`). A source declares its own number as the standard one
under its own key; the sources' numbers of one standard are one filter, one sorting and one
feature of the model.

The list of works is sorted by one choice of every order alike: the prediction, the date of the
update, the date the application first saw the work, the surprise, and every number the list can
be sorted by — the standard ones first.

## Requests answered slowly

Every request of the browser is timed from its arrival to its answer (`request/SlowRequests`, a
filter after the guard of access); one that took `recommend4me.slow-request` (500 ms) or longer is
written to `slow-requests.log` in the data folder, and to `app.log`: its method, its address with
the query, the status, the milliseconds, and how many other requests were being served when it
came — those it may have waited behind.

## What a request computes

A request of the browser never waits for the queue of the computations, nor runs one (`AGENTS.md`, "A request never
waits for a computation"), but for these, each the owner's word:

| What | Why it is the request's | Source |
|---|---|---|
| The vector of the line searched for (`TextVectors.query`) and its pieces' vectors | The search is the answer: one short line through the encoder | the owner, 2026-11-19 |
| The work the user opens, made on the spot, no model touched: its texts' vectors where there are none (`TextVectors.encodeOwn`), its chances, its expectation (`Scoring.scoreItem`) — on its screen and on the site's page alike | The user marks it at once | 2026-11-19: "when we open the page, I want to begin marking" |
| The language a work's texts are written in, told as they are written (`WorkLanguages`: their first pieces through the detector till it is sure) | It is no hard operation | 2026-12-11: "telling the language as a new chapter is written should be no hard operation" |
| The place of a line searched for in a work shown (`findSearchPlaces`, `SearchPlaces`): the pieces of the field of the passage nearest by meaning, of its windows from 5 before the passage to 5 after it, made by the encoder and held against the line's (docs/search.md, "The place") | No index may be larger than the text it indexes: the pieces of every chapter kept were ~350 GB of the ficbook dump, its text ~70 GB | 2026-12-15: "such a computation in a request is OK"; "search not within the window but in the whole chapter, or say ±5 windows from where it was found" |
| The passages that support tags in a work (`getTagsByText`, `answerTagByText`, `PieceReading`) | Encode only the selected chapter windows and tag names for the request. Storing token vectors for every chapter would exceed the size of the text. | The owner approved computing these passages on demand in [#163](https://github.com/vlsergey/recommend4me/issues/163). |

## The site as the interface

On the pages the sources want, the extension also shows the work as the application knows it,
so the site itself is an interface of the application (`GET /api/pages?url=`): a panel with the
prediction, the grade buttons, what the prediction rests on and the tags; on the site's own tag
elements the model's chance and the user's ✓ and ✕, the user's and the suggested tags after
them; the worked out pairings and characters in lines of their own under the site's; "+ / −" on
every review and picture of the work; the prediction and the grade on every card of a list
(`POST /api/pages/cards`); on an author's own page, by every count of the author's works the site
shows (ficbook's menu of a profile: works, co-authored, beta, gamma; author.today's works over an
author's page), a mark when the source keeps
another number of them — the count the page said kept with the site's author (`site_author`'s
`works_seen`, `coauthored_seen`, `beta_seen`, `gamma_seen`), told against the items having the
author in the facet of the role (`PageView.authorCounts`), so the
user knows the site's list is worth opening. A source says where these go by `PageDecor` — CSS selectors of its
pages — and which work a page or a card's link is of by `Source.itemIdOf`. Everything is changed
through the same calls as the application's own interface.

## Browser tracking

The extension gets the URL patterns from `GET /api/capture/patterns`. For each matching page the user
opens, it sends the rendered DOM without its own additions to `POST /api/capture`. The application
passes the page to the matching source and keeps the HTML in the source's part store (`CapturedHtml`).

A source reports the state of a known work's own page through `ItemStore.availability`. A missing
page (`NOT_FOUND`), a confirmed removal (`GONE`) and a hidden work (`HIDDEN`) describe that site alone.
The last observation and its time live in `item_availability`. A newer successful visit clears the reason.
Cards in a feed, missing chapters, failed requests and older stored copies cannot do so. A notice of
unavailability leaves the last readable HTML in place. Automatic requests for the page and reviews skip
unavailable items. Explicit visits and downloads remain possible. Local processing, grading, training,
search and the membership of the work stay unchanged.

Ficbook reports the site's 404 block at the work's own address. F95zone reports HTTP 404 and 410 on
the thread. A 403 there may be a browser challenge and keeps its existing retry rule for that version.

The two dates in `captured_page` serve different purposes.

- `captured_at` records when the page was captured. The plugin receives this original date on every
  parse and can use it to select the rules for the site's layout at the time.
- `read_at` records the last successful parse of the stored page. A failed parse leaves it null.
  When the source store opens, the application retries pages with a null `read_at` in the background,
  oldest first.

After a successful parse the site's `captureWithKeys` returns the items and the exact keys of the facts it read.
If it reports neither items nor facts, the application drops the empty response and keeps any earlier useful
capture of that address. A failed parse stays unread. A plugin can throw `PageNotReady` when a chapter
needs a matching work or table of contents. The next opening retries it with the original capture date.
On a retry that gives nothing, the application removes the matching unread row and its body under the
same lock. A concurrent replacement survives. V95 marks previously read snapshots with unknown keys
for this check. An empty key array on an unread page requests recovery of missing data only.
During recovery existing chapter texts and reviews remain intact, including chapters removed by the site.
The original URL can supply the participant and their role, even when two pages show the same cards.
H2 keeps the keys in `captured_page.content_keys`, alongside the two dates. V94 calls the plugin's `pageKeys`
for older pages in portions with their original URL, capture date and HTML from RocksDB, without replaying writes.

The background task `cleanCapturedPages` runs per site. The date of its last successful start selects newly read
keys. A first pass groups keys in memory by the plugin's `pageKeyGroup` to select candidates. For every exact
key there must be a strictly later capture with that key, possibly on different pages and across queue runs.
Cleanup checks that the bodies still exist without parsing HTML again. A missing body, an unread page
or an unknown set of keys cannot justify deletion.
A concurrent change to the saved pages cancels the deletion and schedules another turn. Only the saved page
and its HTML are removed. Works, their fields and their texts remain in their own stores.

Changing a parser or a shared helper such as `PageText` does not trigger a reparse. To apply a fix
to saved HTML, clear `read_at` for the affected pages. The next store opening will pick them up.
See [migration V67](../app/src/main/resources/db/source/V67__captured_pages_dated.sql) and the
[reparse scenarios](../app/src/test/resources/features/site-pages.feature).
