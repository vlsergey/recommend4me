# The dictionaries: `dictionaries`

`dictionaries.mv.db` — The user's dictionaries, one of them for every content type: the tags of every site as the user merges, names, links, binds to Wikidata and ignores, what is counted and encoded of them in the background, and the universes with their characters. Backed up on every start.

| Table | What it holds |
|---|---|
| `dictionary_change` | a change of a dictionary the works are drafted by, as it was written: a universe or a tag whose meaning to its works changed, or a site's fandom or tag bound anew (`source`, its key on the site), when it was applied — the documents of the list having it asked to be written anew (`applied_at`; none: it waits) —, gone a week after |
| `dictionary_date` | the last change of the tags of a content type, of universes, or of character relations. These dates survive the cleanup of individual changes. |
| `normalized_tag` | a tag of the user's: its id, the name the user gave it, whether it is ignored, whether it keeps its works out of the library (`keeps_out`: a work any site tags with it, or with a tag under it, is not kept), its group (`tag_group`, "misc" till sorted), the AI agent that made it (`said_by`, "ai-notes/<model>"; none of the owner's or a site's, the owner's word on it clearing it); when it was said to keep its works out (`kept_out_at`) and when the works it keeps out were last removed (`works_removed_at`), waiting between the two (`removal_waits`, what `keepOutWorks` takes) |
| `normalized_tag_universe` | a universe a tag is bound to by hand, a row each, with who bound it (`said_by`: none of the owner, else the AI agent's name; an agent changes only the links of agents): a tag of universes is offered to the works of those universes alone ([tagging](../tagging.md), section 3); those the sites say are read of `site_tag_fandom`, never copied here |
| `tag_group` | the groups of the tags, one list for the whole application, seeded by the migrations (V70, and `form` and `situations` by V82): the key the interface words, its place in the order shown, whether a work not graded hides its tags of a universe behind an eye (`spoiler`) |
| `site_tag` | a site's tag bound to a normalized tag, with its name and works as last counted |
| `site_tag_fandom` | the site's own fandoms of its tag, as the site says them (AO3's "Parent tags"), by the site's keys, every one: a tag is of the universes the fandoms of its sites' tags are bound to (`fandom_site`), said by the site |
| `tag_stat` | a tag's works, graded and liked among them, as last counted (its sites are those of its bindings, `site_tag`); the name worked out of its entry or its sites' tags (`calculated_name`) and the rule it was worked out by |
| `tag_vector` | the vectors of every name of a tag by a text encoder's plugin and model — what the tags by a work's text find the windows closest to a tag by (the pieces of the names, which their places are found by, made as they are asked and kept nowhere since V110) |
| `normalized_tag_parent` | a tag under another |
| `normalized_tag_distinct` | two tags the user told apart |
| `normalized_tag_merge` | a tag merged into another whose answers are still to be moved |
| `normalized_tag_entry` | an entry of a catalogue (Wikidata) a tag is bound to |
| `tag_entry` | an entry of a catalogue as it was read |
| `tag_entry_text` | the labels, aliases and descriptions of an entry by language |
| `tag_entry_above` | the entries an entry is a kind of |
| `tag_entry_too_general` | an entry the user said is too general to be a tag above others: offered so no more |
| `tag_offers` | the offers of the tags' graph as last worked out with the names of the tags, in the queue of the computations: a request reads them, never waits for them |
| `tag_text_model` | the model of how close a tag and its place in a chapter are when the work has the tag, learnt from the user's answers: the slope and the intercept, and every answered tag's own bias |
| `normalized_author` | a writer of the user's, whatever accounts the sites know them by; when the list of their works last changed (`works_at`) and when their top was last made of it (`manner_at`), waiting since a change after it (`manner_waits`, its index the order `makeAuthorManners` takes them in); the top of the words of their works (`word_top`, the sum of the works' tops); what the texts of their works are made of (`text_counts`: their words and characters by their classes, beside the top — what the model of the sizes reads of every author) |
| `site_author` | a site's author bound to a normalized author: at first of their own, merged by the user on the evidence of their works, never of their names, or by a place another site's author lists as theirs; several of one site may be one. Why it is with the others (`merged_by`): none of the one the normalized author was made of, `USER` — the user merged it, `PLACE` — the page of the author `merged_by_source`/`merged_by_author` lists it among their places on the web, `NAME` — a key of no works whose name another key of the site with works has: given by the name alone by a dump, by its own key by the site's page since. Of `USER`, the model that said the two are one person when it was not the user by hand (`said_by`, none — the user). How many works of every role the author's page on the site showed last — written or translated (`works_seen`), co-written (`coauthored_seen`), beta-read (`beta_seen`), gamma-read (`gamma_seen`) —, told against the works the source keeps of them: the extension marks a count that differs |
| `site_author_place` | the places on the web a site's author's page lists as theirs ("Места в сети" of fanfics.me), as it showed them last: the address, and of one that is an author's page of another source, that author (`place_source`, `place_author`) — the same person, merged with them |
| `normalized_author_distinct` | two authors the user told apart, or said are partly one (`partly`: a part of the works of one is the other's): never offered as one again; the model that said it when it was not the user by hand (`said_by`, none — the user) |
| `normalized_author_entry` | an entry of a catalogue (Wikidata) an author is bound to |
| `normalized_work` | a work of the user's, whatever sites have it; when the user's word on it, or its items, last changed (`changed_at`), and when the documents of its items in the index of the list were last asked to be written anew of it (`listed_at`; `listing_waits` since when it waits again, by which the works are taken); when every kind of it last changed — its answers (`answers_at`), its grade and mark of interest (`grades_at`), its items (`members_at`), the authors and series it is of and what they hold (`groups_at`) —: what the stages of the tasks over the works take it by |
| `site_work` | an item of a site bound to a normalized work: at first of its own, merged when the user says two are one work; several of one site may be one. How much the item says of the work (`fullness`: the characters of its texts, then the values of its facets), and whether the site gives it a value the work is shown by first (`shown_first`: a finished book), measured as it changes: the work is shown with those so shown first, then the one saying the most |
| `normalized_work_relation` | the user's word on two works that stay two: different, one the translation of the other, one a part of the other; of a word "different", when it was last checked against the series of the two (`series_checked_at`, cleared as a work of them goes into another series), waiting while said after it or never checked (`series_check_waits`, its index the order `eraseDifferentInSeries` takes them in) |
| `series_group` | a group of works the user said to be one series ("one series" of two works) |
| `series_group_work` | a work of a group of the user's, in one at most: with the series of the sites, every one of them sharing a work with another one normalized series |
| `normalized_series` | a normalized series by its number, of its content type: when the list of its works last changed (`works_at`) and when its top was last made of it (`manner_at`), waiting since a change after it (`manner_waits`, by type, the order `makeSeriesManners` takes them in), and what its list is filtered and ordered by — its title, every title it is known by, its works, its sites, whether the user's word holds it, whether a page of it is to be visited, on how many sites it has works no other site has an item of (`alone_sites`) —; the top of the words of its works (`word_top`), what their texts are made of (`text_counts`); made anew around the works it changes of |
| `site_series` | a series of a site bound to the normalized series it is of |
| `normalized_series_work` | the normalized series of every work of one |
| `work_pair_journal` | every word the user said on two items being one work or not — one work, different, a translation, a part — and every word taken back (`answer` none), with the word the pair had before (`answer_before`), by the two items as pressed, the newest last: what a word is undone by; `restored`: written of what was kept before the journal was, the word before unknown; `of_series`: a word "different" the application took back, the two works being of one series — by the sites or by the user's words "one series" —, not undoable; `said_by`: the model that said the word, the user having it mark the pairs (none — the user, by hand) |
| `work_rating` | the grade of a work, and the item and version it was given through: one in effect across updates until replaced or withdrawn, earlier releases kept for the model |
| `work_interest` | the user's word on whether a work is interesting at all: its level, 1 not interesting, 2 neutral, 3 interesting |
| `work_facet_correction` | the user's word on a value of a facet of a work: added (true) or taken away (false), and who gave it (`said_by`: none of the owner, else an AI agent's name, [tagging](../tagging.md) section 2a); a tag, a universe, a character by its number (`value_key`), a pairing by the numbers of its two characters, the lesser first (`3\|4`) |
| `work_character_mark` | one characteristic per kind for a work’s character, the code and who chose it |
| `character_mark_history` | original dictionary-based answers preserved by V112, including names the migration could not classify |
| `work_facet_complete` | a work's values of a facet said all named, with who said it (`said_by`: none of the owner, else the AI agent's name; an agent's never over the owner's, [tagging](../tagging.md), section 2a) |
| `work_facet_unknown` | the user's word that whether a work has a value is not clear of it (a pairing): asked so no more, nothing learnt |
| `fandom` | a universe — a normalized fandom: the name the user gave it, whether the characters of its entries are read and given to its works (`characters`), the name of its sites' fandom of the most works (`calculated_name`, worked out), the name it is shown by (`shown_name`, worked out in the queue: the user's, else its first entry's in the user's languages, else the calculated one — a page of the list names its universes by their ids alone; `changed_at` when what names it last changed, a name worked out of what was read before not kept over it); when its sites' fandoms last changed (`sites_changed_at`) and when its name was last worked out of them (`named_at`), waiting between the two (`naming_waits`, its index the order `renameFandoms` takes them in); a work's value of the facet "universe" is its id |
| `fandom_site` | every fandom of every site — the site's own key of it — and the normalized fandom it is, at first the one of its name; its works, counted in the queue and kept (`works`): the screens of the universes read them; when the works naming it last changed (`works_changed_at`) and when they were last counted (`works_counted_at`), waiting between the two, or since it was bound while never counted (`counting_waits`, its index the order `countFandomWorks` takes them in) |
| `fandom_entry` | an entry of a catalogue a universe is bound to, kept in `universe` |
| `fandom_parent` | a universe under another: a work of the child is of the parent too |
| `fandom_distinct` | two universes the user told apart: never offered as one again |
| `universe` | an entry of a catalogue a universe is bound to, as the catalogue gave it — with its characters when a universe bound to it reads them; when and why the catalogue last did not answer of it, asked again after a start (`failed_at`, `failure`): asked again a day later, cleared as it is read |
| `universe_property` | what else the catalogue says of an entry |
| `universe_character` | a character of an entry; the one entry of its universe the catalogue says is the same character (`same_as`, of a pair one-to-one there), how much its item is the real name of the character (`real_name`, the larger the main one), and the entry it is merged into (`main_id`, none of one shown as itself); the entries it is a version of (`version_of`: based on them, P144), and of those the one kept as a character of the universes of the dictionary its entry is bound to (`original_id`, its original, merged into: `main_id`): decided at every reading of the universe, at the user's word and as an entry is bound or taken off, the user's word first |
| `universe_character_property` | what else the catalogue says of a character |
| `universe_character_class` | the classes a character is an instance of |
| `normalized_character` | a character of the user's, by its number, whichever catalogue or site named it — what a work's characters and pairings are answered on and learnt by: the name the user gave it over the catalogues' (`name`, `named_at`); the main character it is merged into, both kept (`merged_into`: read as that one wherever the works' characters are read, its own answers and entries kept; never a chain); the original female and male characters are 1 and 2; every name it goes by (`names`: of every entry of every universe it is of, those shown first — the user's name first of them — made as they change, `UniverseCast`), what the models look for in the works' texts |
| `normalized_character_universe` | a character of a universe (`universe`, the normalized one, `fandom.id`) whose characters are read: every character of its entries, `ignored` when the user's word or its classes leave it out — kept, not deleted, so a choice changed makes nothing anew (owner, 2026-12-14); made at once by every write changing what the universe's characters are (`UniverseCast`), made of every universe by a migration (`V98`); what the models read of the characters, by the universes' keys, knowing nothing of the catalogues |
| `character_entry` | an entry a character is of: of a catalogue (`source` "wikidata", `entry` its item) or of a site (its id, its own key of the character), of the application's own original characters (`source` "oc"); two entries of one character — one merged into the other (`universe_character.main_id`) — two rows of one number |
| `universe_class` | a class of the catalogue, and whether its instances are characters |
| `universe_class_choice` | the user's word on a class of an entry |
| `universe_character_choice` | the user's word on one character of an entry: kept or left out (`included`, none of no word), and of a pair of one character the entry it is (`main_id`: itself, or the other — the pair one character; itself on both — two characters; none of no word), and of a version whether it is one with its original (`original_id`: the original — one character; itself — two characters; none of no word) |

The diagram is made of the migrations by `SchemaDocsTest`: change it with them.

```mermaid
erDiagram
    character_entry {
        VARCHAR source PK
        VARCHAR entry PK
        BIGINT normalized FK
    }
    character_mark_history {
        BIGINT work "null"
        VARCHAR facet "null"
        VARCHAR value_key "null"
        BIGINT tag "null"
        VARCHAR said_by "null"
        TIMESTAMPTZ marked_at "null"
        VARCHAR old_name "null"
    }
    dictionary_change {
        BIGINT id PK
        VARCHAR kind
        VARCHAR source "null"
        VARCHAR value_key
        TIMESTAMPTZ changed_at
        TIMESTAMPTZ applied_at "null"
        TIMESTAMPTZ applying_waits "null"
    }
    dictionary_date {
        VARCHAR dictionary PK
        TIMESTAMPTZ changed_at
    }
    fandom {
        BIGINT id PK
        VARCHAR name "null"
        BOOLEAN characters
        VARCHAR calculated_name "null"
        TIMESTAMPTZ made_at
        VARCHAR shown_name "null"
        TIMESTAMPTZ changed_at "null"
        TIMESTAMPTZ sites_changed_at "null"
        TIMESTAMPTZ named_at "null"
        TIMESTAMPTZ naming_waits "null"
    }
    fandom_distinct {
        BIGINT first_fandom PK, FK
        BIGINT other_fandom PK, FK
        TIMESTAMPTZ said_at
    }
    fandom_entry {
        BIGINT fandom PK, FK
        VARCHAR catalogue PK, FK
        VARCHAR entry PK, FK
        TIMESTAMPTZ bound_at
    }
    fandom_parent {
        BIGINT child PK, FK
        BIGINT parent PK, FK
        TIMESTAMPTZ linked_at
    }
    fandom_site {
        VARCHAR source PK
        VARCHAR site_key PK
        BIGINT fandom FK
        TIMESTAMPTZ bound_at
        INTEGER works "null"
        TIMESTAMPTZ works_changed_at "null"
        TIMESTAMPTZ works_counted_at "null"
        TIMESTAMPTZ counting_waits "null"
    }
    normalized_author {
        BIGINT id PK
        TIMESTAMPTZ works_at "null"
        VARBINARY word_top "null"
        VARBINARY text_counts "null"
        TIMESTAMPTZ manner_at "null"
        TIMESTAMPTZ manner_waits "null"
    }
    normalized_author_distinct {
        BIGINT first_author PK, FK
        BIGINT other_author PK, FK
        TIMESTAMPTZ said_at
        BOOLEAN partly
        VARCHAR said_by "null"
    }
    normalized_author_entry {
        BIGINT author PK, FK
        VARCHAR catalogue PK, FK
        VARCHAR entry PK, FK
        TIMESTAMPTZ bound_at
    }
    normalized_character {
        BIGINT id PK
        VARCHAR name "null"
        TIMESTAMPTZ named_at "null"
        BIGINT merged_into FK "null"
        VARCHAR_ARRAY names "null"
    }
    normalized_character_universe {
        BIGINT universe PK, FK
        BIGINT character PK, FK
        BOOLEAN ignored
    }
    normalized_series {
        BIGINT id PK
        VARCHAR content_type
        TIMESTAMPTZ works_at
        VARCHAR title
        VARCHAR titles
        INTEGER works
        INTEGER sites
        BOOLEAN by_hand
        BOOLEAN to_visit
        VARBINARY word_top "null"
        VARBINARY text_counts "null"
        INTEGER alone_sites
        TIMESTAMPTZ manner_at "null"
        TIMESTAMPTZ manner_waits "null"
    }
    normalized_series_work {
        BIGINT work PK, FK
        BIGINT series FK
    }
    normalized_tag {
        BIGINT id PK
        VARCHAR name "null"
        BOOLEAN ignored
        BOOLEAN keeps_out
        VARCHAR tag_group FK
        VARCHAR said_by "null"
        TIMESTAMPTZ kept_out_at "null"
        TIMESTAMPTZ works_removed_at "null"
        TIMESTAMPTZ removal_waits "null"
    }
    normalized_tag_distinct {
        BIGINT first_tag PK, FK
        BIGINT other_tag PK, FK
        TIMESTAMPTZ said_at
    }
    normalized_tag_entry {
        BIGINT tag PK, FK
        VARCHAR catalogue PK, FK
        VARCHAR entry PK, FK
        TIMESTAMPTZ bound_at
    }
    normalized_tag_merge {
        BIGINT from_tag PK
        BIGINT into_tag
        TIMESTAMPTZ merged_at
    }
    normalized_tag_parent {
        BIGINT child PK, FK
        BIGINT parent PK, FK
        TIMESTAMPTZ linked_at
    }
    normalized_tag_universe {
        BIGINT tag PK, FK
        BIGINT universe PK, FK
        VARCHAR said_by "null"
        TIMESTAMPTZ said_at
    }
    normalized_work {
        BIGINT id PK
        TIMESTAMPTZ changed_at "null"
        TIMESTAMPTZ answers_at "null"
        TIMESTAMPTZ grades_at "null"
        TIMESTAMPTZ members_at "null"
        TIMESTAMPTZ groups_at "null"
        TIMESTAMPTZ listed_at "null"
        TIMESTAMPTZ listing_waits "null"
    }
    normalized_work_relation {
        BIGINT first_work PK, FK
        BIGINT other_work PK, FK
        VARCHAR kind
        TIMESTAMPTZ said_at
        TIMESTAMPTZ series_checked_at "null"
        TIMESTAMPTZ series_check_waits "null"
    }
    series_group {
        BIGINT id PK
        TIMESTAMPTZ made_at
    }
    series_group_work {
        BIGINT work PK, FK
        BIGINT series FK
        TIMESTAMPTZ said_at
    }
    site_author {
        VARCHAR source PK
        VARCHAR author PK
        BIGINT normalized FK
        TIMESTAMPTZ bound_at
        VARCHAR merged_by "null"
        VARCHAR merged_by_source "null"
        VARCHAR merged_by_author "null"
        INTEGER works_seen "null"
        INTEGER coauthored_seen "null"
        INTEGER beta_seen "null"
        INTEGER gamma_seen "null"
        VARCHAR said_by "null"
    }
    site_author_place {
        VARCHAR source PK
        VARCHAR author PK
        VARCHAR url PK
        VARCHAR place_source "null"
        VARCHAR place_author "null"
        TIMESTAMPTZ said_at
    }
    site_series {
        VARCHAR source PK
        VARCHAR series_key PK
        BIGINT normalized FK
        TIMESTAMPTZ bound_at
    }
    site_tag {
        VARCHAR source PK
        VARCHAR tag PK
        BIGINT normalized FK
        TIMESTAMPTZ bound_at
        VARCHAR name "null"
        INTEGER works
        INTEGER graded
        INTEGER liked
    }
    site_tag_fandom {
        VARCHAR source PK
        VARCHAR tag PK
        VARCHAR fandom PK
        TIMESTAMPTZ said_at
    }
    site_work {
        VARCHAR source PK
        BIGINT item PK
        BIGINT normalized FK
        TIMESTAMPTZ bound_at
        VARCHAR version
        BIGINT fullness "null"
        BOOLEAN shown_first "null"
    }
    tag_entry {
        VARCHAR catalogue PK
        VARCHAR entry PK
        VARCHAR url
        TIMESTAMPTZ fetched_at
        TIMESTAMPTZ above_read_at "null"
    }
    tag_entry_above {
        VARCHAR catalogue PK, FK
        VARCHAR entry PK, FK
        VARCHAR above PK, FK
    }
    tag_entry_text {
        VARCHAR catalogue PK, FK
        VARCHAR entry PK, FK
        VARCHAR language PK
        CHAR kind PK
        INTEGER position PK
        VARCHAR text
    }
    tag_entry_too_general {
        VARCHAR catalogue PK, FK
        VARCHAR entry PK, FK
        TIMESTAMPTZ said_at
    }
    tag_group {
        VARCHAR key PK
        INTEGER position
        BOOLEAN spoiler
    }
    tag_offers {
        INTEGER id PK
        TIMESTAMPTZ made_at
        CLOB offers
    }
    tag_stat {
        BIGINT tag PK, FK
        INTEGER works
        INTEGER graded
        INTEGER liked
        VARCHAR calculated_name "null"
        VARCHAR calculated_rule "null"
    }
    tag_text_model {
        BIGINT tag PK
        DOUBLE bias
        DOUBLE slope "null"
        INTEGER answers
        TIMESTAMPTZ fitted_at
    }
    tag_vector {
        BIGINT tag PK, FK
        VARCHAR plugin PK
        VARCHAR model PK
        VARBINARY_ARRAY vectors
    }
    universe {
        VARCHAR catalogue PK
        VARCHAR universe_id PK
        VARCHAR name
        VARCHAR description "null"
        VARCHAR url
        TIMESTAMPTZ added_at
        TIMESTAMPTZ refreshed_at
        CLOB labels "null"
        CLOB descriptions "null"
        VARCHAR languages "null"
        VARCHAR properties "null"
        TIMESTAMPTZ failed_at "null"
        VARCHAR failure "null"
    }
    universe_character {
        VARCHAR catalogue PK, FK
        VARCHAR universe_id PK, FK
        VARCHAR character_id PK
        CLOB names
        VARCHAR description "null"
        VARCHAR url
        VARCHAR sex "null"
        CLOB labels "null"
        CLOB aliases "null"
        CLOB descriptions "null"
        VARCHAR same_as "null"
        INTEGER real_name
        VARCHAR main_id "null"
        VARCHAR version_of "null"
        VARCHAR original_id "null"
    }
    universe_character_choice {
        VARCHAR catalogue PK, FK
        VARCHAR universe_id PK, FK
        VARCHAR character_id PK
        BOOLEAN included "null"
        VARCHAR main_id "null"
        VARCHAR original_id "null"
    }
    universe_character_class {
        VARCHAR catalogue PK, FK
        VARCHAR universe_id PK, FK
        VARCHAR character_id PK, FK
        VARCHAR class_id PK
    }
    universe_character_property {
        VARCHAR catalogue PK, FK
        VARCHAR universe_id PK, FK
        VARCHAR character_id PK, FK
        VARCHAR property PK
        VARCHAR property_value PK
        VARCHAR value_lower "null"
    }
    universe_class {
        VARCHAR catalogue PK
        VARCHAR class_id PK
        VARCHAR name
        BOOLEAN is_character
        CLOB labels "null"
    }
    universe_class_choice {
        VARCHAR catalogue PK, FK
        VARCHAR universe_id PK, FK
        VARCHAR class_id PK
        BOOLEAN included
    }
    universe_property {
        VARCHAR catalogue PK, FK
        VARCHAR universe_id PK, FK
        VARCHAR property PK
        VARCHAR property_value PK
        VARCHAR value_lower "null"
    }
    work_character_mark {
        BIGINT work PK, FK
        VARCHAR facet PK, FK
        VARCHAR value_key PK, FK
        VARCHAR mark_kind PK
        VARCHAR mark_code
        VARCHAR said_by "null"
        TIMESTAMPTZ marked_at
    }
    work_facet_complete {
        BIGINT work PK, FK
        VARCHAR facet PK
        TIMESTAMPTZ completed_at
        VARCHAR said_by "null"
    }
    work_facet_correction {
        BIGINT work PK, FK
        VARCHAR facet PK
        VARCHAR value_key PK
        BOOLEAN added
        VARCHAR name "null"
        TIMESTAMPTZ corrected_at
        VARCHAR said_by "null"
    }
    work_facet_unknown {
        BIGINT work PK, FK
        VARCHAR facet PK
        VARCHAR value_key PK
        TIMESTAMPTZ said_at
    }
    work_interest {
        BIGINT work PK, FK
        TIMESTAMPTZ marked_at
        SMALLINT level
    }
    work_pair_journal {
        BIGINT id PK
        TIMESTAMPTZ said_at
        VARCHAR source
        BIGINT item
        VARCHAR other_source
        BIGINT other_item
        VARCHAR answer "null"
        VARCHAR answer_before "null"
        BOOLEAN restored
        BOOLEAN of_series
        VARCHAR said_by "null"
    }
    work_rating {
        BIGINT work PK, FK
        VARCHAR source PK
        BIGINT item PK
        VARCHAR version PK
        INTEGER grade
        TIMESTAMPTZ rated_at
        BOOLEAN in_effect
    }
    fandom ||--o{ fandom_distinct : "first_fandom"
    fandom ||--o{ fandom_distinct : "other_fandom"
    fandom ||--o{ fandom_entry : "fandom"
    fandom ||--o{ fandom_parent : "child"
    fandom ||--o{ fandom_parent : "parent"
    fandom ||--o{ fandom_site : "fandom"
    fandom ||--o{ normalized_character_universe : "universe"
    fandom ||--o{ normalized_tag_universe : "universe"
    normalized_author ||--o{ normalized_author_distinct : "first_author"
    normalized_author ||--o{ normalized_author_distinct : "other_author"
    normalized_author ||--o{ normalized_author_entry : "author"
    normalized_author ||--o{ site_author : "normalized"
    normalized_character ||--o{ character_entry : "normalized"
    normalized_character ||--o{ normalized_character : "merged_into"
    normalized_character ||--o{ normalized_character_universe : "character"
    normalized_series ||--o{ normalized_series_work : "series"
    normalized_series ||--o{ site_series : "normalized"
    normalized_tag ||--o{ normalized_tag_distinct : "first_tag"
    normalized_tag ||--o{ normalized_tag_distinct : "other_tag"
    normalized_tag ||--o{ normalized_tag_entry : "tag"
    normalized_tag ||--o{ normalized_tag_parent : "child"
    normalized_tag ||--o{ normalized_tag_parent : "parent"
    normalized_tag ||--o{ normalized_tag_universe : "tag"
    normalized_tag ||--o{ site_tag : "normalized"
    normalized_tag ||--o{ tag_stat : "tag"
    normalized_tag ||--o{ tag_vector : "tag"
    normalized_work ||--o{ normalized_series_work : "work"
    normalized_work ||--o{ normalized_work_relation : "first_work"
    normalized_work ||--o{ normalized_work_relation : "other_work"
    normalized_work ||--o{ series_group_work : "work"
    normalized_work ||--o{ site_work : "normalized"
    normalized_work ||--o{ work_facet_complete : "work"
    normalized_work ||--o{ work_facet_correction : "work"
    normalized_work ||--o{ work_facet_unknown : "work"
    normalized_work ||--o{ work_interest : "work"
    normalized_work ||--o{ work_rating : "work"
    series_group ||--o{ series_group_work : "series"
    tag_entry ||--o{ normalized_author_entry : "catalogue, entry"
    tag_entry ||--o{ normalized_tag_entry : "catalogue, entry"
    tag_entry ||--o{ tag_entry_above : "catalogue, above"
    tag_entry ||--o{ tag_entry_above : "catalogue, entry"
    tag_entry ||--o{ tag_entry_text : "catalogue, entry"
    tag_entry ||--o{ tag_entry_too_general : "catalogue, entry"
    tag_group ||--o{ normalized_tag : "tag_group"
    universe ||--o{ fandom_entry : "catalogue, entry"
    universe ||--o{ universe_character : "catalogue, universe_id"
    universe ||--o{ universe_character_choice : "catalogue, universe_id"
    universe ||--o{ universe_class_choice : "catalogue, universe_id"
    universe ||--o{ universe_property : "catalogue, universe_id"
    universe_character ||--o{ universe_character_class : "catalogue, universe_id, character_id"
    universe_character ||--o{ universe_character_property : "catalogue, universe_id, character_id"
    work_facet_correction ||--o{ work_character_mark : "work, facet, value_key"
```
