# recommend4me — rules of the repository

## Tagging books with an AI agent

For AI-assisted marking of works, follow [docs/tagging.md](docs/tagging.md). Section 7 describes the application's
MCP server at `http://127.0.0.1:8095/api/plugins/ai-notes/mcp`. Use its tools, keeping reading separate from matching.
Each agent covers every topic to the fullest extent its own rules allow. Follow the
[evidence rules in §7](docs/tagging.md#evidence-and-omissions) for individual quotes or statements it must omit.
Continue with the rest. An omission alone never justifies a negative answer or closing a field.
Check unfinished works and the six current tops when choosing the next book. Preserve the owner's answers.
Submit matches together by field. Check the [universe kind and pairings](docs/tagging.md#universe-kind-and-pairings)
on every work. Match one `kind` separately from the named universes. After reading the whole work,
mark `pairings` complete once all pairs are resolved, including when there are none.
Complete `universe` once all borrowed universes are confirmed. A crossover discovered later can be
added without reopening it.

The tagging session handles the dictionary while readers and matchers analyse works. Compare proposals
across portions. Group details by what a reader would choose a book for. When two distinct works
support that meaning, apply [§9.3 and §9.7](docs/tagging.md#9-the-rules-of-the-dictionary-for-the-ai),
review the hierarchy, and match the result back to both works. Keep proposals and verified matches separate in reports.

After each work, [review the tagging process](docs/tagging.md#7b-review-after-each-work).
Trace mistakes to the step that caused them, check fixes on earlier examples and compare the next work.

The owner authorizes automatic requests to the `recommend4me (data)` session for missing canonical characters.
After saving the work's statements, send the request without asking again, even if that session is busy.
Follow [the handoff in §7](docs/tagging.md#missing-canonical-characters) and record delivery separately from completion.

## The marking of a work exists twice: keep both alike

The user answers on a work's values in two places with the same behaviour:

- the web interface — `frontend/src`;
- the browser extension, on the site's own page — `browser-extension/extension/page.js` and its parts
  `page-*.js`, one per thing: the values and answers in `page-values.js`, "…" in `page-candidates.js`,
  the field to add a value in `page-add-field.js`, the sites' words in `page-site-words.js`, the facet's
  block in `page-facets.js`, the scale in `page-scale.js`, the changes in `page-changes.js`, the panel in
  `page-panel.js`, the tags by text in `page-tags-by-text.js`, a work's tags by their groups in `page-tag-groups.js`, reviews and pictures in `page-marks.js`,
  the cards of a list in `page-cards.js`, the counts of an author's works in `page-counts.js`, the boxes folded in `page-fold.js` (plain JavaScript, its words in `i18n.js`, those of a work's tags in `i18n-tags.js`; how the parts share
  one namespace is said at the top of `page.js`).

**Every change of how answering looks or behaves is made in both, in the same commit**, and the
commit message says so. A change only one of them can have (the extension has no screen of tags,
the web interface no site's page to mark up) is named as such in the commit message. The screen of
a work (`docs/work-screen.md`) has what a site's page has no room for — its pages, a chip's menu, a
finger's 44 px, the line of fields, the kind's four buttons, a fandom bound from a field — and the
extension stays compact by the owner's choice. Before
finishing such a change, go through the table below and check each row in both places.

**After a change of the extension, bump `version` in `browser-extension/extension/manifest.json`**
and tell the user to update the extension.

| What | Web interface | Extension (`page-*.js`) |
|---|---|---|
| What every site of the work says of a field (`said`), right above the place of answering on it: a row of words per site, the silent on one line, an item never read told apart; a word by what it reached (plain, crossed out, ◌ none); a press on it opens the field's search with the name typed, each name of a pair apart in the fields of characters, added as a new name only once the user changes it. Fields reading the same words (kind and universe; main, secondary characters and pairs) share their rows once, over the group: a word reaches what it reached in any of them, a press goes to the one open field or a line under the row asks which. A facet placed on the site's own page: the other sites' rows alone | `correction/SiteWords.tsx` (`saidTogether`), `universe/FanficSection.tsx` `FieldGroup`, `FacetCorrections.tsx` `FieldBlock` | `saidBlock`, `sourcesOf`, `saidTogether`, `pressed`, `siteWord`, `pressWord` |
| A value as a chip, its look by its state | `correction/FacetCorrections.tsx` `FacetValue` | `valueChip` |
| The order of a facet's values and candidates: the server's (the work's values, then the site's only offered, then the model's offers; likeliest first, a tag above another before it), then the suggested, then those "…" showed — kept while the work is open, a suggestion or a candidate answered on staying where it stood | `facet/valueOrder.ts`, `FacetCorrections.tsx` `ValueLine` | `stableOrder`, `facetBlock` |
| ✓ ✕ ↺ of a value; none of a tag the work has by a tag under it the user said it has (`impliedByAnswer`) — one by a tag under it the site or the model gives (`implied`, ↑) takes its own | `correction/FacetAnswers.tsx` | `answers` |
| The mark beside a value: chance, "site" (`fromSite`), "by tag" (`draftedFrom`), ↑ (`implied`), "by tag" beside ↑ when both | `facet/FacetValueMarks.tsx` | `answers`, `marksOf`, `draftedMark` |
| "✓ all" — the unanswered values, not offered, not implied | `FacetCorrections.tsx` `FacetLine` | `facetBlock` |
| "…" — more candidates; busy only while its own press is; of the characters and the pairings 2 likeliest and 2 most named by the work's texts (3 times at least, with the count) a press, each once; of the tags by their groups, "…" of each group, reading the candidates of that group alone | `FacetCorrections.tsx` `ValueLine` (`AsyncButton`), `GroupsWithCandidates` | `moreOf`, `facetBlock` |
| A value found by its name and added | `FacetCorrections.tsx` `SearchButton` + `AddFacetValue`; characters `universe/Picker.tsx` `Picker` | `addField` |
| "No other …" — shown with no value too; the unconfirmed go; an agent's with a quiet "AI", the owner's ✓ by it making it the owner's (docs/tagging.md, section 2a) | `universe/AllNamed.tsx` `AllNamed`, `correction/AgentComplete.tsx` | `completeButton` |
| An answer: only written; shown once kept, never before, whole — by what the application answers the answers made of the facets it touched (`AnsweredFacet`: a character moved, the other value of a facet of one, a tag above or under); read anew after 2 s of quiet, a read an answer was kept during showing nothing older than the page | `correction/useCorrections.ts` `withAnswers`, `settleLater`; `item/workRead.ts` | `act`, `facetsShown`, `loadLater`, `load` |
| A facet whose values are a scale (the age rating, `steps`): the steps in order, the chosen one with where it is from (the user's / the site's / by the tags with its chance), the model's chance under every other, a step any site lets not faded yet chosen; sites that disagree choose none, each step held marked with its sites; a step pressed is the user's answer, the user's own pressed again taken back | `correction/ScaleChoice.tsx` | `scaleBlock`, `chosenShown` |
| The suggestions of a facet | `suggestion/Suggestions.tsx` | `suggestedChip` |
| Grades and interest, each the user's own word: a grade says nothing of interest, interest of three levels (interesting, neutral, not interesting), its hints by the content type, with no mark where the model places it; on the screen of a work one pressed again taken back, no toast (the cards of a list, which the extension has not, offer one) | `item/useRateItem.ts`, `item/pieces.tsx`, `item/ItemDialog.tsx` | `grades`, `interest` |
| The offers that came after the work was opened stand after a quiet line | `facet/valueOrder.ts` `useLaterOffer`, `correction/FacetCorrections.tsx` `LaterOffers` | `laterOffer` |
| The tags by the work's own text: a button opening a window of its own — under the facet of tags, and in the head of the screen of a work (`item/WorkScreen.tsx`; the extension: in its panel's head) — read again as often as chosen and shown calmly (another list: locked, the rows moved, free after 2 s; a row answered on fades, the rest move up), a row a tag with its place quoted, the words matching its name marked — its name a link to its page, its place a link to the site's chapter — ✓ / not enough / ✕ / not in the work / the red bin of the tag (ignored, as on the screen of the tags) | `tagtext/TagsByText.tsx`, `correction/useCorrections.ts` `answerTagByText` | `byTextBlock`, `byTextRow` |
| A work's tags by their groups (docs/tagging.md, sections 2, 4, 5): under the groups' words in their order, a group of no value not shown, the order of each as above, its "…" after its chips — the offers of the server 3 at least of each group; on a work not graded, the tags of a spoiler group that are of a universe (answers, sites' tags, offers) behind an eye telling how many, opened for the work while it is open; a tag found to add of universes none of which is the work's told so. The AI's notes are no part of it: a tab of the plugin `ai-notes`, the extension showing none | `correction/TagGroups.tsx`, `correction/AddFacetValue.tsx` | `groupedTags`, `tagGroupKeys`, `spoilerHidden`, `readTagNotes`, `otherUniverse` |
| Who answered on a value (docs/tagging.md, section 2a): an agent's answer with a quiet "AI", the agent in its title, taking the owner's ✓ ✕ either of which makes it the owner's | `correction/FacetAnswers.tsx` `AnsweredBy`, `FacetAnswers` | `answers` |
| Character traits are fixed choices (sex: male or female, omegaverse role: alpha, beta or omega), independent of tags. An agent's choice is dotted. Pairings show their members’ traits. Set and take back marks from the chip's menu on the work screen or ✎ beside a main or secondary character in the extension | `correction/CharacterMarks.tsx`, `ValueMenu.tsx` | `marksShown`, `page-character-marks.js` |
| Marks of reviews and pictures | `review/Reviews.tsx`, `picture/Pictures.tsx` | `marks`, `reviews`, `pictures` |
| A list's cards: grade, prediction, interest | `item/ItemBoard.tsx`, `item/pieces.tsx` | `cards`, `fillBadge` |

## A form is designed from its scenarios

A form of marking starts from who answers, when and from what, taken from what was really done, then an
inventory of its fields, and the layout last (`docs/work-screen.md`, sections 1–3). **The source data of a
field stands right next to, above, the place of marking it:** every source, in the field, none in another
view. **What several fields read stands once, over them:** the same words are never repeated field after
field. The plan is walked on real works before it is built.

## The core asks no plugin what it is

The core never branches on which plugin, scorer, suggester or model it holds: no `if` on one's id or
kind, and no flag of a capability the core then checks. **Inversion of control: a plugin or a model
says itself what it needs, and the core does the same for every one of them.** A word given as data
goes through one path — `FittedSuggester.model` is whatever a suggester needs to score a work later, the
core keeps those bytes and scores every work by them (`FacetSuggester.scoring`), whatever is in them;
`ModelMeta.averages` tells what the average work is, and `CatalogueReader.gradedWorks` takes it. A computation that serves one engine
alone is planned by that engine: it listens to the application's events and puts its work in the queue
(`Tasks.plan`). Branching on data — a null of "every work", an empty list — is not branching on a
plugin.

## An optional feature is a plugin

A feature not every user needs — the notes and the decisions of the AI agents (`plugins/ai-notes`; owner, 2026-12-09:
"not the core") — is a plugin, and the core has no trace of it: it declares itself (`PluginFeature`, its id the namespace
of its words, `i18n/<id>.<language>.json`), keeps its own database (`PluginDatabase`: `data/<name>.mv.db`, its
migrations `db/<name>` and schema `schema/<name>.sql` among its resources, backed up with the user's data, checked by
`PluginDatabaseTest`), serves its own API under `/api/plugins/<id>/…` described by its own OpenAPI (`plugins/<id>/api/
openapi.yaml`, its controllers' interfaces generated in the plugin, its typed client in the web interface), adds tabs to
the screen of a work (`WorkTab`, listed by `GET /api/plugins`; its module `frontend/src/plugins/<id>/` registers their
components by key), and reaches the core's data through the plugins' API alone (`PluginWorks`, `PluginTags`,
`PluginUniverses`): what it keeps by the core's numbers it moves itself by the core's events (`WorkMergeEvent`,
`WorkItemTakeOutEvent`, `WorkItemRemoveEvent`, `TagMergeEvent`, `UniverseMergeEvent`), and what it holds of a universe
it tells (`UniversesHeld`). Nothing of it stands in the work's fields nor in the extension. Its scenarios run with it in
the tests' application (`app/build.gradle.kts`).

## A facet is scored by its model kept, with the database refused

Every suggester keeps its model (`FittedSuggester.model`) and the one way to the chances of any work is
`FacetSuggester.scoring` of that model and the work's own features: nothing scores on the task fitted
on, nothing reads the other works of the source to score one. The chain of the facets (`FacetChain`)
reads everything a facet's chances are made of before it — the works of the pass (`WorksRead`), the model,
the dictionary's word, the works' lines — and makes them inside `DatabaseRefused.during`: a connection
asked for there fails at once. A new step of a computation of the facets reads what it needs before it,
never inside it.

## A work's card reads that work alone

The card of a work — the extension's page (`PagesController.item`) and the screen of a work (the work itself of the
databases alone, `ItemDetailsReader.read`; its facets and its prediction each by a request of its own,
`ItemModelsReader`, docs/ui.md section 19) — reads the work's own items, their facets and the values of their own ids,
runs them through the chain of the models, and reads the names of the candidates it gives by their ids (owner, 2026-11-19: "an
attempt to load ALL the values of any dictionary while loading the card of one work must fail"). A card is given no
`WholeReads`: a reading of a whole dictionary or of every binding there — of the fandoms, the universes' characters, the
tags' bindings, a facet's every value or name, every work of several items — takes one, and does not compile there. A
new step of a card reads by keys (`bindingsOf(source, keys)`, `dictionaryOf(values)`, `CharactersRead.ofValues`); a value the model
does not know is told by what the work's own universes read already (`BeyondModel.side`).

## No repository gives a whole table

No repository returns every row of a table as objects — no `all()`, `findAll()` or the like (owner, 2026-11-20:
"findAll() must be forbidden in any repository of real objects"; the offers of authors read 2.6 million pairs of
works for every request, 4 GB each, and six requests took the whole memory). **A page is chosen in the database** — its
filter, its order and its limit in SQL, the total counted by the same filter — and only its rows are read whole
(`DuplicateChoice`, `AuthorCandidateRepository.page`); **rows are read by their keys**; **a computation over every row
streams them** (`CandidateReads.forEachChance`) and keeps only what it needs. What a page is ordered or
filtered by and is not a column is computed by a background work and kept as one (the chances of the pairs of works,
the tallies of the pairs of authors). The methods reading a whole table that are left are being converted one by one.

## A work is a normalized work; a site's item is what a site says of it

Every item of every site is bound to a normalized work (`work/WorkRepository.kt`), at first one of its
own; "one work" merges two. A translation and a part stay two works, related.

A series is a normalized series as well (owner, 2026-11-27: "the series are an entity of the same order as the
authors, the works, the fandoms, the tags"), named by its number (`normalized_series`): the series of the sites sharing
a work and the user's groups of works said one series are one, as `SeriesJoin` joins them, kept with its works and its
series of the sites and made anew around the works it changes of (`SeriesBinding`) — read by keys, never joined anew at
a reading.

- **Of the normalized work, in the dictionaries:** the grade, the mark of interest, the user's word on
  values and fields. `RatingRepository`, `InterestRepository`, `CorrectionRepository` and
  `UnknownRepository` read and write them by the item, every item of a work seeing them alike: nothing
  is copied between items.
- **Of the model:** a work is one row, made of all its items (`model/WorkFeatures.kt`, `Catalogue`); the
  prediction is the work's, written to each of its items. In the list a work is one row
  (`item/ItemList.kt`); the card is of a finished book's item (`StandardValue.shownFirst`), else of the item that says the most — measured as the item changes and kept
  with its binding to the work (`site_work.fullness`, `Works.measure`), read in that order
  (`WorkClusters.shown`, `fullestFirst`), never worked out at a request.
- **Of the site's item, in its source:** its own data and texts, parts, pictures, reviews and the marks
  on them, the answers on the passages of its text.
- **New data about a work** goes on the normalized work, never on an item, and travels in
  `WorkMembership.merge` and `takeOut`.

## The interface follows its rules: `docs/ui.md`

How the web interface and the extension behave when their data changes and when the user presses is
written in `docs/ui.md`: a list read again shown calmly (`useCalmUpdates`), a locked list's buttons
disabled, a button busy only with its own work, an answer kept and then shown, the choice of how often an
area reads itself again, layout by CSS alone. **Read it before any change of a screen**, and keep it current:
a new rule of the interface the owner gives is written there.

## One-time work is never a part of the application

What is done once — an import of a dump, a fix of the data, a migration of a store — is not built into
the application: no mode of a source, no button, no job, no plugin interface of it (user, 2026-11-17, of
the ficbook dump's import). **A change of what an older version kept into what a newer one keeps is a
migration of the database** — it is of every user's databases, not of the owner's alone (owner,
2026-11-27, of the normalized series made of the series the sites and the user's groups kept); a
migration needing another file reads it itself, given its place (`V45__normalized_series_made`). **A
tool run once outside the application is for what touches no other user's data** — the owner's own
import of a dump. Either one's code goes when it is done; a migration stays by its number. **A constant of a site** is
the one thing of the owner's data shipped to every user (owner, 2026-12-16: "the site is not added out of nowhere: it is
a constant of the SITE, not of the user's data"): computed by a tool of `tools` that stays — the centres of the full-text
vectors (`tools/full-text-centres`) — and kept in the configuration the site's plugin carries (`recommend4me/*.yaml` among its
resources, read with every plugin's as the application's own and bound typed by Spring: `plugin.PluginConfiguration`); so
is **a constant of a content type**, of every site of it, kept in the application's own configuration — the directions
of the sets of its reviews and screenshots (`tools/set-directions`, `recommend4me/set-directions.yaml`; owner,
2026-12-16: "a constant of the type and the field"), one space for every site, as the model of the grade is one of the type —,
what it was computed of and when told in it — a constant changed comes with a version of the application, and what was
made of it is made anew by that version's migration, no work of the queue watching for it (owner, 2026-12-16), computed again a month later at the soonest; nothing of the user's own works is so. What the
application keeps of the data it wrote is described where that data is read.

**The code of a migration is in the package of the migrations, and nothing else is** (owner, 2026-12-03: "everything
used for the migrations must be in the package of the migrations; nothing decided by the graph of the calls — filtered
by the name of the package"): the application's in `db.<kind>` (`db.source`, `db.dictionaries`, `db.app`), a plugin's in
`db.<plugin>`, its helpers and the classes that give it its files beside it. What a migration alone needs of the
application's code is copied there (owner: "copy the implementation") — a migration does what it did as it was written,
whatever the application's code becomes (`db.ffn.CyrillicMisread`) — or the migration reads by what the application
itself reads by (`PartStore.texts`, as `V28__item_text_classes_filled`): no method outside `db` is called by migrations
alone. A test of a migration is in its package too.

## A request never waits for a computation

A request of the browser never waits for the queue of the computations, nor runs a computation:
`Tasks.run` fails on the thread of a request (`task/Requests.kt`), in the tests as on the
user's machine. A request writes what it was told, plans the work that follows (`Tasks.plan`) and
answers with what there is — what the works made and kept, with a mark that more is coming (202,
`pending`), the interface asking again till it is there. A test standing for the background runs it
in `inBackground` (the thread of a Spring test is bound to a request). The computations a
request may run are the owner's word each, listed in `docs/architecture.md` ("What a request computes"); no other.

**What a status shows of a work is put there by the work** (owner, 2026-11-30: "the requests of the status of the
works running cannot do operations that need counting the works in the database"): the code doing a work tells its
numbers as it goes — done, failed, left — kept in the memory or in its state (`Job.setState`), or handed to the one
keeping the status once; a request of a status, asked again and again, reads them and counts nothing: no `count()` of
a table, no rows read to tell how many (`PictureVectors.progress`, `CatalogueJobs.scrapeProgress`). A number nothing tells as
it goes is not shown.

**`Tasks.plan` is the one way the background is scheduled**: a work, when it is due, why, and what
it does — no executor or timer of a component's own. **A work plans no other work** (owner, 2026-12-16: "the tasks generate events (meaningful ones), other
works, reacting to these events, schedule themselves — at most with the anchors they need"): it tells what it did by an
event of the entity it changed, and every work that reads that plans itself of it, by the event's listener;
`EventFlowDocsTest` fails a work leading straight to another. An event is of one entity and one change — never a relay
of many causes told as one (the works' data changed) that its listeners take apart by a flag. Planned again before it begins, a work is done
once; planned while one alike waits its turn, it is that one. **The queue has two priorities** (`TaskPriority`,
owner, 2026-12-21). Urgent tasks (`asked`) run first when the user is waiting for a result, such as an explicit
training or duplicate search, a comparison or the model for an opened graded work. All other tasks are
`background`, including automatic updates after user edits and every batch over works and chapters.
A task inherits the priority of the running task that triggered it, including through event listeners
(`InheritedPriority`, a `ScopedValue`), unless it names its own. Within each priority the longest waiting task
runs first. Model fields take up to 10,000 works per turn (`WorkFields`, owner, 2026-12-24).
Manners and predictions take up to 1,000 each. The regular tasks start with the oldest stage date
(`NextWorks`), irrespective of marking or rating. Fitting the grade and interest models also restarts two
tasks going down from the highest previous grade and model interest respectively (`PredictionOrder`, owner,
2026-12-25). All three prediction tasks write both predictions and share the completion date of each work.
Each further batch (`Tasks.again`) joins the back of the
background queue. A task running is never stopped, but one that can go on from where it
stopped — the encoding of the works' texts and chapters, from its cursor — asks between its steps whether
a task the user asked for waits (`Tasks.outranked`), and gives way: planned again, "yielded" (owner,
2026-11-20). **The user pauses the background works from their page and lets them go on** (owner, 2026-12-06,
`BackgroundPause`): no task begins, the one running gives way as to a task the user asked for, and the card is set
aside (`CardHealth.aside`) — nothing new is put on it, and what is kept on it between works (ONNX Runtime's sessions)
is let go as soon as nothing runs on it, the requests computing on the processor meanwhile; kept across a start. Whatever
keeps something on the card beyond a work lets it go so. What is not a computation — reading the sites' pages
and pictures — stays out of the queue.

**A work of the queue takes what it is to do by dates or by keys, and tells which** (owner, 2026-11-27: "every task
that has inputs remembers the date of the inputs it was run for, and the works — the next portion — are chosen by that
date"; "fix it at the level of the framework of the tasks"). **The rule is in the types** (owner, 2026-11-28: "not
only that it cannot be run wrong, but that the code cannot even be written wrong"): every kind of work is a value of
`KeyedKind` — a stage over the works by the dates of its works, the keys kept with it, what lacks or waits chosen in the
database by a condition of its own rows (`MISSING`: the tags of no vector, the universes of no name shown, the items
changed after their document was written — owner, 2026-12-15: "there must be no tasks of several anchors"; a row keeps
when it was done, never a place among the changes kept apart) — or of `WholeKind` — a model fitted on everything it learns of, what the user asked of
everything —, made in `task/TaskInputs.kt` alone, a `TaskKind` of none failing the tests. A `Task` is of its kind, and
`Tasks.plan` and `Tasks.run` of a `WholeKind` alone give the body `WholeReads`, the argument every reading of a whole
table takes: a stage, a consumer, a work of keys, a request, a card, a listener have none, and such a reading does not
compile there. `WholeReads` is given by the queue alone (`TaskInputsTest`), valid on its thread for the body's time —
the threads a work reads side by side on are given what it read before them —, and to the few requests the owner let
read everything, each a value of `WholeGrant` of the owner's word (the search by meaning, the likest by meaning),
`WholeReads.granted` called in their places alone. **Rows asked by many keys are found by the index**: by
their whole keys (`WholeKeys`, `(a, b) IN ((1, 2), …)`), by the first columns of a longer one joined to the keys asked
(`AskedKeys`: `UNNEST(?)`, `AskedPairs`: `UNNEST(?, ?)`) — never `a = ? AND b IN (…)`, which H2 takes by `a` alone, walking its every
row. **A list of keys is written into the statement, never bound** (`oneOf`, `pairsOneOf`; 2026-12-11): a list bound,
`IN (?, ?, …)`, H2 compares every row it found with, key after key — the facets of a portion of 10 000 works 3.5–8 s, of
the keys written 7 ms. **A reading of some rows or of every one says which in its type** (`Which`: `Which.of(keys)`, or
`Which.every(reads)` of what the queue gave) — never a null of "every row", which a request could pass as well.
**A screen never reads whole: it reads a page**, its order, its limit and where it goes on from chosen in SQL. A kind
that still reads everything to find what changed is told so (`TaskInput.WHOLE`) and is being converted, one after
another.

**The queue is kept in the application's database, and a start plans nothing "just in case"** (user, 2026-11-18):
the queue is one row of every kind of work and of what it is of (`task`; owner, 2026-12-15: "one table describing the
task: not a queue of tasks with arguments, but a queue of the possible kinds of tasks"), keyed by its code, its content
type and its source — common, of a type, of a source and its type —: its status (scheduled, running, done), the
anchor of its next run and its plan, so a stop or a crash leaves it to the next start, where its owner takes it
(`Tasks.resumption`) and plans it again; the anchor, the dates, the outcome and the results of its last run
(`RunningTask.result`), and how long its last five runs took. **A work has no arguments: what it is to be done of is told by the rows themselves**
The owner of a task may supply one arbitrary anchor (`Tasks.plan`, `Tasks.again`, owner, 2026-12-25).
The queue stores it as text separately from the plan time and passes it back on resumption.
A row keeps when what
the work reads of it changed and when the work did it, and waits between the two (a generated column, its index the
order the work takes the rows in: `fandom.naming_waits`, `normalized_tag.removal_waits`, `facet_value_synonym.
relating_waits`), never in the memory alone: a work resumed does what the rows say, not everything because what was
asked was lost (owner, 2026-11-19: "the queue is kept in the database: nothing is to be run at a start just because it
is a start"). A removal is journaled in the rows too (`removed_item`: when it was begun and when its item went, when
its documents were taken out of each index; owner, 2026-12-15: "removals through journals, or soft deletes followed by
the deletion of the rows"). **What
the databases date is not named at all:** a row changed keeps the date of its change, set by the write that changes it
(`item.changed_at`, `normalized_work.changed_at`), and a work over it reads what changed since its own last run, whose
date it keeps with what it wrote (the index of the list, `ListIndexing`; owner, 2026-11-21: "why name them and keep
the names at all?"). **A stage of the tasks over the works keeps no pass, no horizon, no mark** (`StagePortions`; owner,
2026-12-14: "there must be no notion of a pass, of its horizon and the rest"): of every work the date the stage last
did it — when its portion was taken, before it read its models and the sites' data —, and of every source the date a
trigger requires every work done after (`StagePortions.require`: its models fitted anew, an encoder of another). A work
is due when the stage did it before that date, or before a kind of its own data it declares it reads changed
(`WorkStage.reads`, `WorkDatum`) — two columns of one row —, and while the stages it waits for (`after`) have nothing to
do of it. A task takes one portion of them in its order, marks them done, dates what came out other
than it was by the same moment, and plans itself again while more are due. The descending prediction tasks
keep an inclusive upper bound so that ties can span batches. The shared date excludes completed rows.
No stage resets another's work. The predictions of the works are kept in the index of the list alone
(`ListPredictions`), written in place where they change as it keeps them, three digits. A start plans a work only of
what the data say — an index of another format or not brought to every work (`SearchProvider.current`), a type never
searched — never every work again in case something changed while the application was down: what changes then is a
tool or a migration, which asks for what follows itself. **What is checked of a site's or a type's data is checked as
its files are opened** (`SiteStoreOpenEvent`, `TypeStoreOpenEvent`, told by `StoreOpenings`): in the application every
file is opened at the start, and every site and type told then; in the tests as a scenario first reads them — a check
listens to the event of the one site or type it is of, never walks every site at the start. What is of no one site or
type — the queue, the backups, the rounds, the dictionaries — stays a check of the start.

**What leads to what is documented of the code itself: `docs/events.md`** (owner, 2026-11-19: "a
procedure that generates the diagram by the code of the service: which outer event leads to which
inner events, and to the planning of which background works"). `EventFlowDocsTest` reads the compiled
application and the plugins' API (`flow/CodeRead`, `flow/EventFlow`) and writes the document anew
when the flow changed — commit it with the change: a new arrow is a change of behaviour, seen in the
diff. Of the same flow `TaskGraphTest` writes the graph of the kinds of the works the page of the background works
draws (`frontend/src/task/task-graph.ts`: what every kind may lead to, through any events; owner, 2026-12-15: "build
it of the code"; and the events between the kinds, shown by the user's choice, owner, 2026-12-16) and fails by a kind or
an event leading back to itself — commit it with the change too; its names are literal, so the interface does not build
while a kind has no word in `background-tasks` or an event none in `events` (`frontend/src/task/*-i18n.<language>.json`). The code is written so the
flow can be read of it:
- an event is an object of a class some `@EventListener` listens to, made where it is told;
- a work is planned by `Tasks.plan` or run by `Tasks.run`, its `TaskKind` named in the method
  that plans it — directly, in a field of a `Task` or a `TaskKind`, or by a method giving one — its
  body the lambda made right before; a place whose kind is named nowhere so fails the test;
- a lambda handed to an object's constructor runs where that object calls a function value;
- a call of a method of an interface of the plugins' API may run the plugin, which may call back
  every method of what it is handed: hand a plugin no more than it needs (a context that writes
  only where the plugin is to write).

**An event is named by the entity it is of, what of it, and what befell it: `<Entity><What><Change>Event`**
(owner, 2026-11-19: "every event of it named: WorkTagChangeEvent, WorkFandomChangeEvent, etc."). The
entity is the one the data is of (see "A work is a normalized work"): `Work…` of the work — its grade,
interest, a field the user answered on (`WorkFieldChangeEvent`), its grouping, its prediction —
`SiteItem…` of a site's item — its writing, chapters, pictures, texts, sets, cast, the marks on its
reviews — and the dictionaries and the models by their own names (`TagChangeEvent`,
`FieldModelFitEvent`). Never an event named by the work of the code that tells it.

**A kind of task of the queue is named by what it does to what: a verb and its object**, the entity named
where there is one (owner, 2026-11-19: "searchWeights -> ...?"): `fitSearchWeights`, `encodeSiteItemTexts`,
`makeSiteItemSetVectors`, `scoreWorks`, `countFandomWorks`.

**Every kind of work and every reason of the queue is a value of the API** (`TaskKind`,
`TaskReasonKey` in `api/openapi.yaml`): `Work.what` is a `TaskKind`, a reason planned that the API
does not list fails as it is planned, and the interface words them by the typed translation — a word
missing in any language fails the build of the interface (owner, 2026-11-19: "a missing translation
must be caught as the interface is built"). A new kind or reason is added to the API and to the
words together: a kind's name to `background-tasks`, a reason to `task`; a new event the graph shows to `events`.

**Nothing of the application starts a thread or a timer of its own: it asks `Background`** — the works of
the queue begun when due, the jobs of the sites, the rounds done again and again, what one work does side by
side (`Background.sideBySide`), and a source's own work (`SourceContext.inBackground`: a plugin starts no
thread either). In the application these are threads (`background/Threads.kt`, its configuration
`BackgroundThreads`); in the tests nothing runs by itself (`HeldBackground`, `recommend4me.background=held`):
a test says `background.run()` where the application would have done it by now, and it is done at once,
whole. No test waits for the background — no `waitFor`, no sleep, no polling (user, 2026-11-18).

## The speed of a computation before its last digits

In the implementation of an algorithm, speed comes before the precision of the last digits:
numbers kept in half precision (fp16) in the memory and on the card, sums taken in another order,
the card's products against the processor's, a multiply and an add fused or not — whatever moves
only the last digits of a result is taken for speed. A test of such an implementation compares
within those digits, never bit by bit. This is of how an algorithm is computed, not of which one:
the model, its loss, what it reads and the rule it chooses by are chosen for what they give.

## The form and the rules of the code

**Kotlin is formatted by ktfmt**, kotlinlang's style, lines of 120 at most (Spotless): run
`gradlew spotlessApply` once, right before committing Kotlin — never in the middle of the work, where it
rewrites files being edited; `spotlessCheck` of the CI's build fails what is not formatted so.
**Its rules are detekt's default profile as it is**: a class of 600 lines at most, methods short and
simple, numbers named, no exception caught but the one meant. Detekt runs before every module's tests.
No baseline, no rule turned off: a finding is fixed. The one exception is a boundary that must
outlive whatever fails — a background loop, a step of the start, a call of a plugin: there
`@Suppress("TooGenericExceptionCaught")`, with a comment saying why it is a boundary.

**The card's memory is had only in a block** (owner, 2026-11-20): `cublas.withMemory(least, most) { memory -> }`,
or of an object that holds its rooms while it lives `cublas.memory(least, most)` closed by it — the block given what
the card has free now, no more than `most`, refused (`NoCardRoom`) below `least`; every array on the card made of it,
none beyond its size nor beyond what the card has free; everything freed at its end. Windows refuses the card no
allocation (WDDM): it moves the card's memory to the main one, and the work goes through the bus — the graph of the
duplicates ran 70 times slower so. A refusal is the caller's to fit itself: a smaller block, another way, the processor.
**A graph of ONNX Runtime runs on the card in batches its free memory lets, and gives it back** (owner, 2026-11-27,
after a reranker's search held 14 GB of 16 and the fields multiplied on the processor): every run goes through
`onnx.inBatches`, the plugin telling what a run of its graph takes (`RunMemory`, measured of the graph — the least
`gpu_mem_limit` a run of each of several shapes goes through), each batch made as large as the room the card has free
as it begins (`FreeCardMemory.withRoom`, held while it runs), the runtime's arena given back as the run ends; a row
with no room runs on the processor. A graph of one's own on the card (`onnx.onCard`) is opened and run within a room
held so too. **The measure is kept beside the plugin's tests and checked in every build** (owner, 2026-11-27): the
plugin's `*RunMemoryTest` measures its graph on a card (`RunMemoryMeasure`, tagged `ci`, run by its name with
`-PallTests`) and writes `src/test/resources/run-memory/<graph>.txt`, commit it; the check of every build
(`RunMemoryRecord.checkTold`) fails when the measure has grown stale — another ONNX Runtime, another model file, a
shape the plugin runs (its largest batch among them) not measured, a memory told below the measure or far above it.

**The scripts — the web interface and the extension — are linted by Biome**, its recommended rules
(`biome.jsonc`; `npm run lint` in `frontend`, `gradlew :app:lintScripts`): a file of 600 lines at most.
Biome lints alone, it formats nothing.

**The extension's page is checked by the types of the API too** (owner, 2026-12-16: "fix that it was technically possible
at all", of a tag's answer taken back by the request of a field's word): its parts are plain JavaScript, and
`frontend/tsconfig.extension.json` checks them in every build of the web interface, what their JSDoc names of the API
the API's own types (`browser-extension/page-types.d.ts`). **A choice between requests is made by a tagged union of the
API, never by which optional fields a value happens to carry**: every value an answer is given on carries what names it
(`ValueRef`: a tag, a universe, a character, a pairing, a word), the request chosen by its kind in a switch that leaves
none out (`valueAnswer.ts`; `answerValue`, `unanswerValue`, `unknownKind` of the extension), and a value the interface
puts together itself takes it from what the application answered — left out, it does not compile.

**The tests of a local build — of a compiling and a restart of the application — take a minute at most, all of them
together.** A test class of more than a few seconds, and every test of a large volume of synthetic data, is tagged
`@Tag("ci")` and runs in CI alone (GitHub sets `CI`); locally it is run by its name when the feature or the scenario
it tests is worked on (`gradlew :app:test --tests "*Name*" -PallTests`). **The minute is checked** (owner, 2026-12-07:
"a check that the tests run no more than a minute, so that the long tests are not forgotten to be sent to GitHub"):
`localTestsMinute`, finalizing every module's tests of a local build, fails it past a minute of their running, naming
the slowest suites to tag. Every push is followed by watching the CI run of the full tests on GitHub till it ends, its
failure fixed.

**The database deletes nothing by itself** (owner, 2026-12-04, #38: "I fear permission to delete blindly may lead to
some global problem — at the level of the DBMS DELETE CASCADE is forbidden"): a new foreign key refuses the delete of
the row it refers to, never `ON DELETE CASCADE` (the universes' and the fandoms' made so,
`V63__universe_deletes_restricted`); the code deletes what it means to, each table by its keys, and a removal of an
entity the user's data hangs on is asked first — a request counting what goes, shown and confirmed (`EntryRemoval`,
docs/ui.md section 12).

**A new database is made by its schema, an existing one by its migrations**: `schema/<kind>.sql` holds what the
migrations of `db/<kind>` leave and names the last of them (`-- version <v>`), and an empty file is made by it at
once, its history of the migrations begun at that version and written by the application itself — no Flyway runs on a
new file (`database/Schema.kt`). **The migrations run in the tests only to test themselves** (owner, 2026-12-12:
"flyway must not run in the tests at all, but for one test of every database checking the migrations"): every other
test's files are made by the schemas, and the files of a site, a type or a plugin opened as a scenario first reads
them (`recommend4me.databases.when-asked`, owner, 2026-12-12). A migration is written as before and its schema with
it: `SchemaTest` (`PluginDatabaseTest` of a plugin's own database) compares the two and writes the schema anew from
the migrations, its version too, when they differ — commit it with them. A plugin's migrations of a source's file
(`db/<plugin>`) have a schema of their own, `schema/<plugin>.sql`, what they leave on the application's schema,
written by hand with every new one of them, its version the last of them (`SourceSchemaTest`; `Database.pluginsMade`):
a migration of the data an older file kept never runs on a new one, where it may not fit the application's tables of
today. **A migration of many rows goes a portion at a time, each kept as it is done, and tells the log how far it is
every few portions** ("tags of K of N works keyed anew in T s"): a start it holds locks the file, and nothing else
tells how long it has left (2026-11-18, of ficbook's V4 and V22). **Any code that may run long — a migration, a pass
over every row, a computation of the queue — tells the log its progress and the expected time of its end once a
minute** (owner, 2026-12-01; `LoggedProgress`).

**Every test of the application inherits `BaseTest`** and sets nothing of the context of its own — no
`@TestPropertySource`, no `@Import`, no configuration nested in a test class: Spring starts the application once in a
process of the tests, with the cheapest plugins (the naive Bayes suggester). What a scenario needs otherwise it sets as
the user would — a setting, taken back after. The classes share the application's data: each writes and checks by keys
of its own, a scenario whose models must be of its own works alone has a site of its own (`SiteSource(id)`), and what
the background works out is checked after `background.run()`.

**The tests are of scenarios, not of classes, and a new scenario is written in Gherkin** (owner, 2026-11-30: "we write
scenario tests, not tests of a class"; "the scenario tests on cucumber"): a `.feature` of
`app/src/test/resources/features`, its steps in the package `scenario` of the tests, by the entity they are of
(`scenario.capture`, `scenario.item`), run in the one application of the tests (`ScenarioApplication`, a `BaseTest`).
A site's pages it reads are the test fixtures of its plugin (`<plugin>/pages/<name>`), its plugin in the tests of the
application as it is installed. Every test of the application is a scenario (#149): JUnit is left to what is no
scenario — a library's own, the card's, a database's file.

**A step observes only what the user sees of the data's use, never the data's structure** (owner, 2026-12-07: "there
can be no steps that validate the structure of the data itself — only the result of its use"; "if no one used these
vectors, there could be no steps validating them or counting on them"): a scenario does what the user does — through
the API the web interface and the extension call — and checks what a screen, the extension or that API answers: the
work found by its new words, the chance offered on its screen, the pair's measure in the window of the duplicates. No
step reads a table, a repository, a field or a mark of the index of the list, a file of a store or the answer of an
SQL statement to check it, nor writes one to set a state the user could make otherwise; data nothing the user sees
reads is checked by no step — it goes. Two things are no structure (owner, 2026-12-07): an outer failure — "a write to
the database fails of an outer cause", "the application stops in the middle" — is a state of the world outside, and
the step making it makes it as it can; and a step turning the names a scenario gives into the application's numbers
and back is a convention of writing scenarios, not a check. What an older version kept is no scenario's either: a
migration brings it to what the application keeps.

**No method is dead, and every one is called by the tests** (owner, 2026-12-03). `gradlew deadMethods` reads the
compiled classes of every module and of their tests (`build-logic/src/main/kotlin/DeadMethods.kt`, ASM) and fails the
build — the CI's too — by a method nothing calls, hands or overrides; a call of a test counts. The defaults of a
function's parameters are a method too (`f$default`): no call leaving one out, they go. A method only its framework calls (an annotation, an override of a supertype's) is no finding. The JSON of the web interface and the
application is the API's, described by `api/openapi.yaml` and generated; a class the application keeps as JSON itself —
a column of a database — is marked `@StoredAsJson`, and of it and of every class of the types of its properties the
accessors and the constructors are Jackson's to call, in both checks (owner, 2026-12-03: "for the JSON coming in we ignore
the writing, for the JSON going out the reading"): none of them made private. `gradlew test uncalledMethods -PallTests
--continue` writes what no test called while every test ran (`build/uncalled-methods.txt`, the CI's artifact) — the
scenarios and the tests of JUnit alike (#149), left out but what no test can reach (owner, 2026-12-03): the classes of
the card's work (`OnCard`) and the methods only they call; the package of the migrations of the databases (`db`), told by
its name alone, run on an older database alone; the launcher and the stop (`NotForTests` — the fewest such: whatever a test can reach otherwise
is tested, real threads, the backup at a start and the card's restart among it); and the plugins no test application
had are given one — Wikidata asked through the application's client, its answers saved, a scorer and a reranker
chosen by a scenario as the user would. Brought to nought (2026-12-03), it fails the build by any once every test ran —
the CI's, or of `-PallTests`. A method a change leaves uncalled gets its scenario in the same change.

**A class or a file too long is split by meaning, never by its length.** Each new one is about one thing
— an entity, a step, a purpose the reader names ("the dictionaries of the facets", "the choice of what
a work is shown with"), named after it and holding all of it: never "part 2", never a cut where the
lines ran out, never a bag of helpers. If the honest name of a piece is a kind of code rather than a
thing it is about, the cut is wrong.

**One name, one meaning** (owner, 2026-11-26). Functions of one name in one scope do the same thing of
other inputs — one work or many, a text or its bytes —, never different things: `of(site)` beside
`of(author)`, a `set(key, value)` of settings beside a `set(itemId, signal)` of signals, `strings(out, list)`
writing beside `strings(input)` reading are named apart (`ofSite`, `setSignal`, `writeStrings`).

**The application asks the outside world by one client: Spring's `RestClient`, given by the application** (owner,
2026-12-03: "for HTTP access, RestClient everywhere in the application, not the plugins'"): `source/SiteClient.kt`
makes it — the JDK's HTTP client, its timeouts, no redirect followed but by `SiteHttp.asked`, which tells where it came
to — and every plugin is given it by its autoconfiguration, every download of the application's (the pictures) uses it;
in the tests it asks the fake sites (`FakeSites`). No plugin and no class makes a client of its own. **An outside API is
described by OpenAPI and its client generated** (owner, 2026-12-03, of Wikidata): `plugins/catalogue-wikidata/api/
wikidata.yaml`, Spring's interfaces of HTTP (`@HttpExchange`) generated of it, made of the application's client with the
API's address.

**A type changes in every interface it crosses** (owner, 2026-11-26). When what a value is changes — a
work named by the site's id becoming the application's number of it — the plugins' API, the OpenAPI
contract and the formats of the files change with it, to the right type, an array of primitives where
it is many (`LongArray`, not `List<String>`): never a number passed as text, never a value converted at
the boundary to keep an interface as it was. A work is named everywhere by its number (`item.internal_id`);
the site's id (`item.site_id`) is only what a source reads of its pages and makes addresses of
(`ItemHead.siteId`, `StoredItem.siteId`, `Source.itemUrl`, `Source.siteIdOf`).
