# The rules of the interface

How every screen of the web interface (`frontend/src`) and every view of the extension
(`browser-extension/extension`) behaves when its data changes and when the user presses. A new
screen, list or button follows them, and a change of an old one brings it to them. How a form of
marking is laid out is in `work-screen.md`; this file is about behaviour.

## Startup before the application is ready

A browser opening a screen during startup sees the launcher's page at that same address. It shows
elapsed time and the current step, including the name of the database being opened. It keeps the
original path, query and fragment when the application takes over. The page is independent of the
web interface's build and uses its language preference. While startup is pending it checks once a second.

A warning names the plugin and the SHA-256 prefix of its version. Details show the failed reference.
No decision is selected in advance. The user can exit, load once, allow that plugin or all plugins until
revoked, skip this version or skip the plugin until a check passes. Each answer applies only to the
warning on screen. The next warning starts with no choice selected. Settings lists the saved decisions
under Plugin startup. Revoking one takes effect on the next launch.

## 1. A list read again is shown calmly

A list whose rows have buttons is never redrawn under the user's finger. It is shown through
`lib/useCalmUpdates.ts`, whatever made it change: a word kept, a refresh, "load more", a filter or a
search changed. The list just read is held against the one shown.

- **Nothing changed:** nothing happens.
- **The same rows in the same places, a word of one of them changed:** it is shown at once. Nothing
  moves, nothing is locked.
- **Another list** (a row more, a row less, another order): the list is **locked** and every row
  moves for 1 s from where it stood to where it stands now. A new row fades in. The list takes
  presses again 1 s after the rows stop, so a row that moved is never pressed by the click meant
  for the one that was there.
- **A row answered on that leaves the list** (`remove`): it fades where it stands for 0.5 s, the
  rows after it move up into its place for 0.5 s, the list locked meanwhile.
- **A word kept on a row that stays** (`change`): the row shows it in its place at once.
- **A list read while the rows move** waits till they stand.

Every row is given `rowRef` of its key. The extension's lists do the same (the window of tags by text:
`byTextBlock`).

Where: `item/ItemBoard.tsx` (the list of the works: a card of a grid moves across as well as down),
`marking/MarkingTable.tsx`, `duplicate/DuplicatesScreen.tsx`, `duplicate/PairJournal.tsx`, `author/AuthorOffers.tsx`,
`author/AuthorsScreen.tsx`, `series/SeriesScreen.tsx`, `tag/TagList.tsx`, `tag/HierarchyOfferList.tsx`,
`tagtext/TagsByText.tsx`, `universe/SimilarUniverses.tsx`, `universe/SameCharacters.tsx`; `tag/SimilarTags.tsx` does the same by
itself, made before the hook.

## 2. A locked list shows that it is locked

While a list is locked:

- every button of it is `disabled`, and looks so;
- the list has `pointer-events-none` and `aria-busy`;
- its heading shows the spinner.

A click that does nothing must look like a button that cannot be pressed, never like a fault. In the
extension: `b.disabled` while `state.locked`, with a dimmed `.r4m-button:disabled`.

## 3. A button shows only its own work

A button is busy (spinner, disabled) only while its own press is at work: `components/AsyncButton.tsx`
in the web interface, `act` with its `about` mark in the extension. It is never busy because of the
state of a query: a list read anew in the background is not the button's work. A button that reads
something ("load more") reads it in its own handler (`queryClient.fetchQuery`), and the list shows it
once it is there. A button stays in its place while it works; it does not vanish while its own
reading is under way.

## 4. An answer is kept, then shown

A press is sent at once and shown once the server has kept it, never before. After an answer only
what is on the screen changes. The list is not read again because of it — with two exceptions:

- the auto-refresh of the area is on (section 5);
- a list of a dictionary, whose order a merge changes (tags, universes alike one), is read again
  2 s after the last press, in the background, and shown by section 1 (the tags: `tag/tagQueries.ts`
  `useTagsChanged`, the tag the application kept shown at once in every list of the tags).

A word kept on a work shown — a mark of a picture or a review, a verdict on a match — is put into the
work as it is shown (`item/lists.ts` `keptOnWork`, and into what its prediction shows, `keptOnPrediction`), the work
not read again for it.

A grade and a mark of interest given on a card of a list are told by a toast offering to undo them, and a card graded in
the list of the ungraded leaves it at once. On the screen of a work, and in the extension, they are taken back by
pressing them again, no toast shown (owner, 2026-12-05).

The Updated tab is a subset of Graded. A site's update later than the standing grade marks the work on its
card and screen and in the extension. A version label alone, first seeing a copy with no date, and a change
of interest leave it where it was. Grading the work again clears the mark. Withdrawing the grade moves
the work to the ungraded list even when an older grade remains in its history.

No polling is started by an answer. A `pending` mark is asked again only for work the user pressed
for on that screen, or on a screen with nothing on it yet.

## 5. An area that reads itself again lets the user choose how often

Every part of the web interface that reads its data again by itself has, in its heading, the choice
of how often (off, 1 s … 1 min) and after it a button reading it now — an icon alone; while the area's
reading is under way, by itself or pressed, the icon turns and the button takes no press. All of it is
one component, `components/Refreshable.tsx` (owner, 2026-12-15: "to minimise the duplicated code and be
rid of the errors"): an area is named by its id alone; the component keeps the choice in the browser's
localStorage (`<id>.refresh`), off till the user chooses, the same wherever the area is read on the page,
and reads by the reading it is given (the query's key and method) as often. `Refreshable` hands its child
what it read and the controls, which the child puts where its heading has them — a screen whose bar
stands over its rows is the child, the rows a component of their own given what was read;
`RefreshableSection` is a card whose heading takes the controls by itself, its child given what was read
alone. What is under way — a job running, a computation the user asked for — is read again every 1.5 s
whatever the choice (`pending`). A part with no controls of its own (the header's status, the jobs in
the header, the model of the grades in its row) reads as its area by `useRefreshable`. Nothing outside the
component tells how often an area reads, and no area reads itself again otherwise.

## 6. A wait of a moment marks nothing

A busy mark of a whole area (a list read anew) is shown only once the wait has held for 300 ms, and
then for 400 ms at least: `lib/useShownLate.ts`. A list back in a moment does not flash.

## 7. Layout by CSS alone

Layout that reacts to the room it has is done by CSS (flex-wrap, container units, the components'
own classes). A width is never measured in script: no `ResizeObserver` of a layout. If script looks
like the only way, ask the owner first.

## 8. Filters and choices are kept in the browser

A filter of a list, a sort, a tab that says how a list is shown is kept in the browser
(`lib/usePref.ts`) under the screen's own key, by the content type when it depends on it
(`universes.has.<type>`). Changing one starts the list again from its first page.

The first button in the works filter bar refreshes the loaded pages and their count, keeping the
current tab, search, filters, sort order and layout.

## 9. What is compared is the server's word

A screen that tells how alike two things are lays out what the server sends, never guesses it
from which numbers are missing (owner, 2026-11-20, of the sites' universes and characters shown "not
compared" though the search compared them). The window of a pair draws `DuplicatePair.rows`
(`duplicate/PairFields.kt`): every row's field, its group — compared, both having it but not
compared, of one work alone — and its measures; a measure the search takes but did not take of a
pair is "not measured", never "not compared". The interface knows only how a kind of measure looks
(`duplicate/fieldVerdict.ts`, a kind not drawn fails the build); a new layer of the search shows
in the window with its words alone (`PairLabelsTest`).

## 10. A value is never shown by its id

The user never sees a number of the application in place of a name (owner, 2026-11-20): a tag, a universe, a
character, an author, a series is shown by a name a person wrote. Its own name, the user's word, the label of its
entry, a site's name of it. A name that is missing is a fault of the data or of the code that names it. It is fixed
where the name is made, never covered in the interface:

- a tag's name worked out in the background is of its sites' tags, those of no work too (`TagCounting`), never its id;
- a draft names an existing value: a universe merged into another takes its drafts with it (`FandomEditing.merged`).

A fallback `?: key` in a place that names a value is a fault waiting to be shown: name it by what there is.

## 11. A list that comes in versions says it is not done

A list whose server makes it in steps — a page of the list of works searched (`item/ItemBoard.tsx`,
`item/pageVersions.ts`), its versions told apart by their works and their order alone — shows every
version as it comes: an early, rougher one at once rather than the right one half a minute later (owner,
2026-11-26). While a later version is coming, a line over the list, taking no room, says what the search
still does (`ItemBoard.refining.<step>`), and the search line shows it busy; each new version is shown by
section 1, the cards moving to their new places. The last version has no step, and the line goes. Only a
page not shown yet is shown so: a page read again keeps what it shows till its last version.

Where the line is said in a work shown by the passage nearest by meaning is asked apart, once its card is shown
(`search/useSearchPlaces.ts`; docs/search.md, "The place"): the cards shown together, each with its passage once while
the line is the same. What comes takes the passage's place in the card and on the screen of the work, nothing else of
the card moving; the snippet the user judges stays the passage the card came with. A place not found leaves the
passage, and nothing says it was asked.

The **Formula** order limits the predicted grade to 0–10 and interest to 0–100% before multiplying.
For example, a grade of 21 at 50% gives 5 and ranks below 8 at 80% (6.4). Without an interest mark
or estimate, the limited grade alone counts. Ties go first to the higher original grade and then
to the higher original interest. The separate grade and interest orders keep their original values.

The list of works counts matching site items before grouping them (#166). The server pages these items
in order, then sends one card per work in that page. The first item encountered sets the position of
a work. Its card can come from a different matching item. The board keeps the first card per `work`
across pages. It follows `nextOffset` while more rows are needed, even when a page adds no new cards.
The length of the list on screen does not determine the next offset.

The board requests the count after receiving the first page. The count is shared across pages and
sorts with the same filters. Changing a filter leaves the old count behind. A slow or failed count
keeps the cards usable and scrolling follows the cursor. A text search returns the size of the matches
it already has with each version of the page, so the board never repeats the search for the count.

The server gives one list of a page, its cards as the index of the list holds them — their title,
numbers, prediction, what the search found —, and the interface reads itself what their sites say —
their cover, links, the user's grade and interest — and their facets, the two at once
(`item/useCardFill.ts`; owner, 2026-11-30: "the server does not return the data in two guises, of the
search and of the sites: the UI requests the sites' data itself after the backend returned something of
the search"), of the cards it does not show already: a card on the screen is taken as it is shown, with
what the page tells anew of it. A card's grade and interest buttons are disabled till the user's own are
read (`ItemSummary.partial`), a grade never given over one unknown.

Both list layouts omit rejected values. Cards exclude them before limiting the visible chips and
computing the "+N" count and its tooltip. The work screen still shows them for review and undo.

The offers of the authors' duplicates come so too (owner, 2026-11-30: "the card of a pair need not be made
in the same answer: give the authors' ids and the other information of DuckDB to draw the answer quickly,
and the UI loads what it needs of the cards of the pairs"): a page of them is its rows as the store of the
search keeps them — the two ids, the chance, the works matching and expected, the sites, the word said —,
and the interface reads the cards of the rows it shows itself, a page of them a request
(`author/AuthorOffers.tsx` `useOfferCards`, `readAuthorOfferCards`): the authors, their works and the pairs
of them. A row's answers are disabled till its card is read: an answer names the authors of the sites. A
card is kept by its pair in the cache of the queries — another tab, another filter, a row answered on leave
the others as they are —, read again where its authors changed — of the two merged, of every pair once a
search has ended —, the card shown till the new one comes: an answer moves no other row. A row whose card
comes of none — its pair gone from the store with an author merged into another — leaves the list as a row
answered on does, no word left in its place.

The works of the marking of a value — a pairing, a character, a tag — come so too (owner, 2026-12-01: "show only
those kept in the index"; "give the information of the index, as on the other pages, and the UI loads the rest"): a
page of them is the works the index of the list holds the value of — the site's, the model's kept, the user's word on
top —, or those the user answered on, in an order of the list's own (by the formula, the interest, the grade, the
update, the addition), chosen, ordered and counted in the index, each row its work and the user's word; and the
interface reads the cards of the rows it shows itself, a page of them a request (`marking/MarkingTable.tsx`
`useMarkingCards`, `readMarkingCards`): the title, the description, the lines of the sites, the tags and the model's
chance, made of these works alone. A row's answers are disabled till its card is read; a card is kept by its work in
the cache of the queries; a row whose card comes of none leaves as a row answered on does.

The website and browser extension show a missing, removed or hidden page next to the site it belongs to.
The link and the usual controls remain active. Each copy of a work has its own status. Only a new
visit that reads the work itself clears that site's notice.

## 12. A removal taking the user's data is confirmed, told first how much

What takes the user's data with it — an entry of a catalogue taken off its last universe, leaving the dictionary with
its characters and the answers on them (`universe/EntryRemoval.tsx`) — is never done at one press (owner, 2026-12-04:
"I fear permission to delete blindly may lead to some global problem"): the interface asks the server what it would
take, and a window tells it — every count as the server counted it, what stays — till the user confirms or cancels.
The server refuses such a removal unconfirmed (`entryRemovalUnconfirmed`).

So is a merge of two characters (owner, 2026-12-10: "a merge shows what it will do before it is confirmed",
`universe/MergeCharacter.tsx`): the character found by its name, the window tells what the server says the merge would
do — the one it goes into (of one merged into another, that other), the characters going with it, how many works'
answers are read as the main one's — before the user confirms. It takes nothing: parted, the character is what it was,
so a parting is one press.

## 13. What the user did not ask for is offered folded

A search made by itself as a screen opens — the catalogue's entries of a tag bound to none, searched for by its name
(`tag/TagEntry.tsx`) — is told by the line it was asked by and folded to one line of what it found, a press unfolding
it (#108): the name of an abbreviation ("AU") finds a country, a metal and a unit, and that does not stand open above
the tag's own data. A press that would change more than it says says it on its button: an entry that would give a tag
its name is "Bind and rename to …".

## 14. A pointer over a list re-renders nothing

The card under the pointer or the keys (`item/ItemBoard.tsx`) is marked by an attribute of its element
(`data-selected`, styled by CSS), never by the state of the list: a card is a `memo` of stable props — its index, the
callbacks of the board made once, the scale of the model read once for every card — and re-renders only when its own
work changed (#80).

## 15. A change of language reads again only what is worded by the server

What the server words in the user's language — the list found by a search of words — marks its query `worded`
(`api/worded.ts`), and a change of language reads again those alone (#84); everything else is words of keys the
interface translates itself. The interface's own words come in a chunk of each language (`i18n/words.<lng>.ts`), the
screens and the dialogs in chunks of their own as they are first opened (#83).

## 16. A spoiler is hidden before it is drawn, and opened by a press

What would spoil a work not yet graded (docs/tagging.md, section 4: the tags of a spoiler group that are of a universe;
in the tab of the AI's notes, the statements of such a group) stands behind an eye that tells how many it hides; a press opens that group
for the work while it is open, never for good. The line of the tags waits for the groups to be read before it is drawn
(`correction/TagGroups.tsx`; the extension: `readTagNotes` before the page is drawn): a spoiler never shows for a
moment and goes. What is hidden counts nowhere it would tell itself — "✓ all", the sites' words reaching it.

## 17. Who answered is told quietly; the owner's press makes an answer the owner's

An answer an AI agent gave (docs/tagging.md, section 2a) is shown as an answer is, with "AI" in small print by its chip,
the agent named in its title; it takes the owner's ✓ and ✕ — not the one button taking an answer back the owner's
answers have —, either writing the owner's answer in its place (`correction/FacetAnswers.tsx` `AnsweredBy`; the
extension: `answers`). Character traits prefix each name on its chip and in pairings, sex before role
(`жен!Гарри Поттер`, `бета!Драко Малфой`). An agent’s prefix is dotted and names the agent in its tooltip.
The pairing sign and member order use the sex in this work, falling back to the catalogue when cleared.
The work screen’s menu and touch sheet and the extension’s ✎ button
open **Character traits** for a main or secondary character. Sex offers male and female. Omegaverse role
offers alpha, beta and omega. The two choices are independent. Choosing a value replaces the previous one
in that field and pressing the selected value clears it. Each change appears after the server confirms it.
Both interfaces explain that choosing a characteristic confirms an unconfirmed character. Pairings display
their members’ characteristics. Changes are made on the character’s own chip.

## 18. A box put into a site's page folds, and stays folded on the site

What the extension puts into a site's page as a box of its own — the panel of a work, a facet's block — has "▼" first
in its head (owner, 2026-12-13: "so that they do not stand in the way of reading"): pressed, the box shows its head
alone — the panel its prediction, grade and way to the application, a facet's block its name —, "▶" unfolding it, at
once, nothing read nor drawn anew. The choice is kept for the site, in the page's own localStorage (`page-fold.js`): a
box folded stays folded on every page of the site. A facet answered on the site's own elements of its values is no
box, and does not fold. The web interface has no site's page, and nothing of it folds so.

## 19. A screen shows each part as it comes, every part of its own source read apart

A screen whose data come of several sources — databases, plugins, models — reads each of them by a request of its
own, and shows each part as it comes, the rest meanwhile marked as coming (owner, 2026-12-13: "split the loading of
the card into logical entities belonging, for example, to different databases, plugins, models"). What is shown first
is asked first, the rest once it is in: asked beside it, the parts of the models held its reads back seconds. The
screen of a work reads three (`item/workRead.ts`), the work first, then its facets and its prediction side by side:

- the work as its sites and the user say it, of the databases alone, no model run (`GET /api/items/{source}/{item}`) —
  the head, the texts, the numbers, the chapters, the reviews, the pictures, the series, the sites: shown at once, the
  card's prediction and facets as the list keeps them;
- its facets, their chances made now by the chain of the facets' models (`…/facets`) — the form of the answers, and
  what the head and the left page show of the facets;
- what the model of the grades makes of it now (`…/prediction`) — the prediction, put on the card wherever it is shown,
  what moves it, what each review, picture and chapter moves it by, the marks of other works alike.

Their keys are under the work's own (`item/lists.ts` `facetsKey`, `predictionKey`): whatever reads the work anew reads
its parts anew. An answer is shown in the facets (section 4) and a read of them it came during is stale as the
work's (`readFresh`).


## 20. A time of another day is shown with its date

A moment shown by its time of day alone is read as today's: one of yesterday looks like one to come (owner,
2026-12-15, of "current as of" on the page of the background works). A time of another day than today is written with
its date before it (`i18n/format.ts` `formatTime`) — wherever a moment is shown so: when a work of the background began
and ended, as of when a stage is current, when the card was lost.

## 21. The graph of the computations stands still

The queue shows two priorities (owner, 2026-12-21). Urgent tasks (`asked`, lightning icon) run first.
Background tasks include automatic updates after edits and batches over works and chapters. Within each
priority the longest waiting task runs first. The next batch takes a new place at the back of the queue.

The queue and graph show three prediction tasks. The chronological task shows the date through which
predictions are current. The two descending tasks show the upper bound of the next batch when available,
as a grade or a percentage of predicted interest (including zero). After training they start at the top again.

The page of the background works draws every kind of computation as a box and what it may start as arrows
(`task/TaskGraph.tsx`; owner, 2026-12-15): the graph is of the code (`task-graph.ts`, `TaskGraphTest`), laid out of
its arrows and its boxes' heights alone, left to right, the way chosen in its heading and kept in the browser
(`task/graphDrawing.ts`; owner, 2026-12-16: "several strategies, the user choosing by a select box") — our own table
(`task/taskGraphLayout.ts`: a kind's column by the way of arrows into it, its row by its neighbours), or the layered
layouts of ELK, its arrows at right angles or curved, and of dagre, each library loaded once it is chosen, its drawing
coming later and the one before standing till then (a library failing, the table drawn and the failure told) —, never
of the queue's data, so a box stays where it stands as the queue is read again and a time of being
current is seen growing in it. A box is as wide as every other: its name cut to two lines, then a line of every content
type the kind runs for — of every site of a type where the sites differ (owner, 2026-12-15: "for different types show
their own time … if the time differs for different sources, show that too") —, all of it on the one line: the type's
mark, the site's short name, the state — running and how long, its place in the queue or planned, done and how long
its last run worked, failed or given up — and as of when it is current, the time short (`formatTimeShort`). A line is a
row of the queue (`TaskRow`: a kind and what it is of, #162), the sites of a type merged into one line where every one
of them is told alike. The graph stands the whole width of the window (owner, 2026-12-16), its columns
spread over it, the queue below as wide as a list is read; the boxes are as wide as the longest such line needs at
least, counted of its words in characters, the graph scrolled sideways where the window is narrower; a box is as high as its lines, its
row as its highest box, the arrows drawn by those heights — nothing measured. The whole name, every row — its last run, what it made, how long its last runs took
and usually take (the mean of the last three) — and every kind a box may start in its hint. Below the graph the queue
lists the same rows twice at most: what runs now, then what comes next — those waiting their turn in its order, then
those planned by when they are due; what was done is told by the boxes alone (owner, 2026-12-15: no list of it).
By default the graph shows every direct arrow. A checkbox hides a direct arrow from A to D only when
another path connects A to D through one or more intermediate boxes. All four layouts apply this choice
after resolving hidden events. The browser remembers it alongside the other two switches (`usePref`; owner,
2026-12-16): the statistics — a box's lines of its rows, on till turned off; off, a box is its name alone — and the
events — off till turned on; on, the events between the kinds are boxes of their own, told apart from the kinds (round,
a dashed frame, the name slanted), the arrows going through them as the code tells them (`graph.flow`), their names in
the namespace `events`, each telling what happened, in the past (owner, 2026-12-16: "the directions of the sets" is
no event; "a field's value answered on", "the data of works changed" are), the kinds' in `background-tasks`. An event may be hidden by its own button (owner, 2026-12-16): it goes from the graph, the arrows
through it going on straight to where it leads; the events hidden kept in the browser, and a button by the switches,
while the events are shown and some hidden, telling how many and showing them all again. A switch turned moves the boxes, never jumps them (owner, 2026-12-16): each moves
from where it stood to where it stands now and grows or shrinks to its height, a box new to the graph fades in, the
arrows hidden while they move (`task/useBoxMoves.ts`, as a calm list's rows move); only where a box stood is measured,
to move it from there — nothing of the layout. No move where the system asks for less motion.
