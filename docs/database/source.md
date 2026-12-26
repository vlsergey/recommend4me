# A source: `source`

`sources/<source>/source.mv.db` — What a site says of its works, one of every source: the works, their facets, numbers, texts, pictures and parts, the pages kept, and their vectors — a compressed form of the same. Recomputable from the site; the source's plugin may add tables of its own (not shown here).

| Table | What it holds |
|---|---|
| `item` | a work of the site, kept by a number of the application's own (`internal_id`: the key H2 keeps the rows by, a row read by it one tree of the file) beside the site's id (`site_id`, unique: a site that changes its works' ids changes it alone — every other table binds a work by its number, `item_id`): its address, title, version and dates; the texts the site gives it, a column each the source's own migrations make (`site_text_<key>`, `SiteTexts.columnOf`: the description, the notes…), read with its row; the value of every facet the site gives a work one of at most, a column each the source's own migrations make (`facet_<key>`, `SingleFacets.columnOf`: ficbook's direction, age rating and status — an `ENUM` of the site's closed list of values; a site's rating in its own word, AO3's "Mature", Molwe's "16+"; a flag of the site a `BOOLEAN`, author.today's "18+" and whether a work is paid for — TRUE, FALSE, or NULL of the site's silence), not a row of `item_facet`; a facet a plugin tells of what the site says — the age ratings of a site's own word of them (`FacetDef.told`), the age rating the site states alone (`FacetDef.givenByOriginal`) — kept nowhere, read with the work's values (`ToldFacets`); the words and the characters of its kept texts, every part's summed as its parts are written (`text_words`, `text_chars`), and its characters by their classes — letters of one, two, three or more bytes in UTF-8, punctuation of one or more, spaces, breaks, the rest (`text_letters_1` … `text_other`) — what a site's count of characters is told of; when what the index of the list holds of it last changed (`changed_at`), and when its document was last written (`listed_at`; none: never written, or asked to be written anew of what its work or a dictionary changed), `listing_waits` since when it waits to be written, by which the writing takes the items; when every outer kind of its data last changed — its title and its texts as the site gives them and the user corrected them (`text_fields_at`, since V68: what the vectors of its texts are encoded by), the rest of what the site says of it (`data_at`), its chapters' texts (`chapters_at`), its reviews (`reviews_at`), its pictures analysed (`pictures_at`) —: what the stages of the tasks over the works take it by, each by the kinds it reads; when the works of the item alone last did it — its texts encoded (`text_fields_encoded_at`), its cast's names (`cast_names_encoded_at`), its sets made (`sets_made_at`) —, each waiting since what it reads changed after (`…_waits`), and when what each made last changed (`text_field_vectors_at`, `cast_name_vectors_at`, `set_vectors_at`), brought into the list as its other dates (since V87); when its site fields and chapters were indexed by words (`site_indexed_at` and `chapter_indexed_at`, V90), waiting independently since a change to the site's data or texts (`site_indexing_waits`) or to its chapters (`chapter_indexing_waits`) |
| `item_availability` | the last time the site showed the work or reported its page unavailable, with the reason when unavailable. A later successful visit clears the reason and keeps its date so an older page cannot undo the visit. |
| `item_facet` | a work's value of a facet (tags, author, fandom…) by its stable key, in the site's order, with its name as the work's page wrote it; of a facet the site gives one value of at most, none: its column of `item` holds it |
| `facet_value` | the name of a value the site names by key (a tag's id), and the key of the name (`name_key`, `NameKey`) it is found by when a site's tag or fandom is bound by its name; when the name was last written (`changed_at`, since V71; none of a name written before) and when it was last encoded (`name_encoded_at`), waiting since a change after it (`name_encoding_waits`, those of no date as of the first of all): the order the vectors of the names of the site's fandoms are made in; of an author's own key whose name works still have by the name alone, when an item written told it (`name_told_at`) and when the works of the name were keyed (`name_keyed_at`), waiting between the two (`name_keying_waits`) |
| `removed_item` | the journal of the works removed from the library: when the removal of an item was asked (`removed_at`) — a soft delete — and when the work of the queue removed it with everything of it (`gone_at`), the item waiting between the two (`removing_waits`), when its document was taken out of the index of the list (`unlisted_at`) and out of the index of the search (`unsearched_at`), each waiting since the item went (`unlisting_waits`, `unsearching_waits`); the row goes once both are |
| `facet_value_description` | what the site says a value means (a tag's own page, what a fandom is of); when it was last written (`changed_at`, since V71) and encoded (`encoded_at`), waiting since a change after it (`encoding_waits`), as of the names |
| `facet_value_synonym` | another name the site gives a value (a tag's synonym): a value of its own, bound to the tag the value is bound to; when the site told it anew (`told_at`) and when the tags were related by it (`related_at`), waiting between the two (`relating_waits`, the order `relateTagsBySites` takes them in) |
| `facet_value_parent` | a value the site puts another under (AO3's metatags and subtags): the tag or the universe of the one put under that of the other; when the site told it anew — or a tag of the two was bound anew — (`told_at`) and when the tags were related by it (`related_at`), waiting between the two (`relating_waits`) |
| `facet_value_vector` | the vector of a value's name, held against texts to tell whether the value fits them |
| `item_number` | a work's number: words, chapters, likes… |
| `text_vector` | the vector of a text read whole, one pass, no windows, with the hash of the text and the encoder; the key of the centre its full-text vector was made by (`full_text`), the full-text vector in the store of the parts under `text:<key>`; what is held of it to know it made read of an index of those columns alone (`text_vector_kept`), not of the rows of the vectors |
| `phrase_vector` | the vector of a short text — a name of a cast, of a tag or of a fandom, a phrase of the search — by the key of the text |
| `picture` | a work's picture: the cover first, then the screenshots; downloaded (`full_file`, its index what `analyseSiteItemPictures` takes the pictures not analysed by the encoder of now from) |
| `item_picture_vector` | the cover's vector and the mean direction of the screenshots |
| `series` | a series of the site — a cycle of works — as its own page, or a list of an author's series, said it last: its page, title, description, status and dates |
| `series_place` | the number of a work in a series of the site, as the site tells it; that the work is of the series is its facet of the series |
| `part` | a part of a work's text — a chapter: what it has, its text and its vectors kept outside the database, in the source's store of parts (`sources/<source>/parts/`, `PartStore`, RocksDB): the hash of its text (a part has a text when it is written), its characters and words counted as its text is written, and when its text last changed (`text_changed_at`); of its windows' vectors — overlapping by half, what the tags by the work's text are held against and what the full-text vectors the search finds a scene of a chapter by are made of — how many (`windows`); when its vectors were written of its text, as it was read for them (`encoded_at`, since V72), and, computed of these, since when it waits to be encoded — a text kept, on the site, encoded never or before it changed (`encoding_waits`) —, what the encoding of the chapters takes them by, the one waiting longest first, and by when they were encoded those encoded before the encoding of now was required; of the full-text vectors of its windows — what the search finds it by meaning by — the key of the centre they were made by (`full_text`); when a whole table of contents of its site no longer named it (`taken_off_at`), its text kept but nothing of the work made of it |
| `set_vector` | a work's set — screenshots, reviews, windows of its text — as one vector of fixed length |
| `captured_page` | A page's address, the first item read from it, the capture time and the time of the last successful parse. A missing `read_at` marks the page for another attempt. The HTML lives in RocksDB (`CapturedHtml`, since V61). The site's plugin returns `content_keys` after parsing, including roles supplied by the address. A page can be removed only when later captures of the same site cover every exact key and the saved bodies still exist. Unread pages and those without reliable keys are kept. |
| `wanted_page` | a request of the site the source wants the browser to make for it — what a tag means — asked once, done when the answer came |

The reviews — the opinions of other readers — and their vectors are kept outside the database, in the store of its parts beside the texts and their vectors (`sources/<source>/parts/`, `ReviewStore` of `PartStore`, RocksDB, since V58, the store of the reviews of its own V58 first wrote moved there by V60): a family of the reviews by the work and the review, their texts compressed by the store, and one of their vectors by the encoder, the work and the review, every review's its own.

The diagram is made of the migrations by `SchemaDocsTest`: change it with them.

```mermaid
erDiagram
    captured_page {
        VARCHAR url PK
        BIGINT item_id "null"
        TIMESTAMPTZ captured_at
        TIMESTAMPTZ read_at "null"
        VARCHAR_ARRAY content_keys "null"
    }
    facet_value {
        VARCHAR facet PK
        VARCHAR value_key PK
        VARCHAR name
        VARCHAR name_key
        TIMESTAMPTZ changed_at "null"
        TIMESTAMPTZ name_encoded_at "null"
        TIMESTAMPTZ name_encoding_waits "null"
        TIMESTAMPTZ name_told_at "null"
        TIMESTAMPTZ name_keyed_at "null"
        TIMESTAMPTZ name_keying_waits "null"
    }
    facet_value_description {
        VARCHAR facet PK
        VARCHAR value_key PK
        VARCHAR description
        TIMESTAMPTZ changed_at "null"
        TIMESTAMPTZ encoded_at "null"
        TIMESTAMPTZ encoding_waits "null"
    }
    facet_value_parent {
        VARCHAR facet PK
        VARCHAR value_key PK
        VARCHAR parent_key PK
        TIMESTAMPTZ told_at "null"
        TIMESTAMPTZ related_at "null"
        TIMESTAMPTZ relating_waits "null"
    }
    facet_value_synonym {
        VARCHAR facet PK
        VARCHAR synonym_key PK
        VARCHAR value_key
        TIMESTAMPTZ told_at "null"
        TIMESTAMPTZ related_at "null"
        TIMESTAMPTZ relating_waits "null"
    }
    facet_value_vector {
        VARCHAR facet PK
        VARCHAR value_key PK
        VARCHAR encoder
        VARCHAR name_hash
        VARBINARY vec
    }
    item {
        BIGINT internal_id PK
        VARCHAR site_id
        VARCHAR url
        VARCHAR title
        VARCHAR version
        TIMESTAMPTZ updated_at
        TIMESTAMPTZ first_seen_at
        INTEGER text_words "null"
        INTEGER text_chars "null"
        INTEGER text_letters_1 "null"
        INTEGER text_letters_2 "null"
        INTEGER text_letters_3 "null"
        INTEGER text_punctuation_1 "null"
        INTEGER text_punctuation_2 "null"
        INTEGER text_spaces "null"
        INTEGER text_breaks "null"
        INTEGER text_other "null"
        TIMESTAMPTZ changed_at "null"
        TIMESTAMPTZ data_at "null"
        TIMESTAMPTZ chapters_at "null"
        TIMESTAMPTZ reviews_at "null"
        TIMESTAMPTZ pictures_at "null"
        TIMESTAMPTZ text_fields_at "null"
        TIMESTAMPTZ listed_at "null"
        TIMESTAMPTZ listing_waits "null"
        TIMESTAMPTZ text_fields_encoded_at "null"
        TIMESTAMPTZ cast_names_encoded_at "null"
        TIMESTAMPTZ sets_made_at "null"
        TIMESTAMPTZ text_field_vectors_at "null"
        TIMESTAMPTZ cast_name_vectors_at "null"
        TIMESTAMPTZ set_vectors_at "null"
        TIMESTAMPTZ text_fields_encoding_waits "null"
        TIMESTAMPTZ cast_names_encoding_waits "null"
        TIMESTAMPTZ sets_making_waits "null"
        TIMESTAMPTZ site_indexed_at "null"
        TIMESTAMPTZ chapter_indexed_at "null"
        TIMESTAMPTZ site_indexing_waits "null"
        TIMESTAMPTZ chapter_indexing_waits "null"
    }
    item_availability {
        BIGINT item_id PK, FK
        VARCHAR reason "null"
        TIMESTAMPTZ checked_at
    }
    item_facet {
        BIGINT item_id PK, FK
        VARCHAR facet PK
        VARCHAR value_key PK
        INTEGER position
        VARCHAR name "null"
    }
    item_number {
        BIGINT item_id PK, FK
        VARCHAR number_key PK
        DOUBLE content
    }
    item_picture_vector {
        BIGINT item_id PK, FK
        VARCHAR block PK
        VARCHAR encoder
        VARBINARY vec
    }
    part {
        BIGINT item_id PK, FK
        VARCHAR part_id PK
        INTEGER position
        VARCHAR title "null"
        TIMESTAMPTZ published_at "null"
        INTEGER chars "null"
        INTEGER words "null"
        VARCHAR content_hash "null"
        INTEGER windows "null"
        TIMESTAMPTZ taken_off_at "null"
        VARCHAR full_text "null"
        TIMESTAMPTZ text_changed_at
        TIMESTAMPTZ encoded_at "null"
        TIMESTAMPTZ encoding_waits "null"
    }
    phrase_vector {
        BIGINT text_key PK
        VARCHAR encoder
        VARBINARY vec
    }
    picture {
        BIGINT item_id PK, FK
        INTEGER position PK
        VARCHAR url
        VARCHAR preview_file "null"
        VARCHAR full_file "null"
        VARBINARY vec "null"
        VARCHAR encoder "null"
        TIMESTAMPTZ analyzed_at "null"
        VARCHAR error "null"
        INTEGER failures
        TIMESTAMPTZ retry_at "null"
    }
    removed_item {
        BIGINT item_id PK
        TIMESTAMPTZ removed_at
        TIMESTAMPTZ gone_at "null"
        TIMESTAMPTZ unlisted_at "null"
        TIMESTAMPTZ unsearched_at "null"
        TIMESTAMPTZ removing_waits "null"
        TIMESTAMPTZ unlisting_waits "null"
        TIMESTAMPTZ unsearching_waits "null"
    }
    series {
        VARCHAR series_key PK
        VARCHAR url
        VARCHAR title "null"
        CLOB description "null"
        VARCHAR status "null"
        TIMESTAMPTZ begun_at "null"
        TIMESTAMPTZ updated_at "null"
        TIMESTAMPTZ seen_at
        TIMESTAMPTZ work_seen_at "null"
    }
    series_place {
        VARCHAR series_key PK
        BIGINT item_id PK, FK
        INTEGER position
    }
    set_vector {
        BIGINT item_id PK, FK
        VARCHAR kind PK
        BIGINT embedding_id
        INTEGER source
        VARBINARY vec
    }
    text_vector {
        BIGINT item_id PK, FK
        VARCHAR text_key PK
        VARCHAR encoder
        VARCHAR text_hash
        VARBINARY vec
        VARCHAR full_text "null"
    }
    wanted_page {
        VARCHAR url PK
        VARCHAR form "null"
        TIMESTAMPTZ wanted_at
        TIMESTAMPTZ fetched_at "null"
    }
    item ||--o{ item_availability : "item_id"
    item ||--o{ item_facet : "item_id"
    item ||--o{ item_number : "item_id"
    item ||--o{ item_picture_vector : "item_id"
    item ||--o{ part : "item_id"
    item ||--o{ picture : "item_id"
    item ||--o{ series_place : "item_id"
    item ||--o{ set_vector : "item_id"
    item ||--o{ text_vector : "item_id"
```
