-- THE INDEX OF THE LIST OF WORKS OF A CONTENT TYPE (owner, 2026-11-22: "study replacing the index, not the full-text
-- one, by DuckDB"; "work"), a DuckDB file of its own (worklist.ListIndex), made by this script as it is new, its
-- tables reshaped in place as this script adds columns that may be null or takes columns or tables away
-- (database.DuckReshaping), and made anew as its tables are other than this script makes otherwise: everything in it is made of the databases again
-- (worklist.ListIndexing, from the first item of every source). Read by H2 too, as jOOQ's classes are made of it.

-- Every item: the work it is of and its rank among the work's items, the shown one 0; whether the work is of several;
-- its dates; whether graded, the standing grade's date, whether any field has an answer, the prediction, the chances of interest, their
-- product after limiting each to its scale, to three digits —; its title as the user corrected it; when every kind of data of its work last changed
-- (worklist.WorkDatum, `<datum>_at`) and the sweep of every stage that last did it (worklist.WorkStage,
-- `<stage>_done`; none of never)
CREATE TABLE item (
    item_key VARCHAR(400) NOT NULL PRIMARY KEY,
    source VARCHAR(100) NOT NULL,
    work VARCHAR(400) NOT NULL,
    work_rank INTEGER NOT NULL,
    linked BOOLEAN NOT NULL,
    updated TIMESTAMP WITH TIME ZONE NOT NULL,
    added TIMESTAMP WITH TIME ZONE NOT NULL,
    graded BOOLEAN NOT NULL,
    rated_at TIMESTAMP WITH TIME ZONE,
    fields_set BOOLEAN NOT NULL,
    prediction DOUBLE PRECISION,
    interest DOUBLE PRECISION,
    model_interest DOUBLE PRECISION,
    expected DOUBLE PRECISION,
    title VARCHAR NOT NULL,
    item_text_fields_at TIMESTAMP WITH TIME ZONE,
    item_other_fields_at TIMESTAMP WITH TIME ZONE,
    item_chapter_texts_at TIMESTAMP WITH TIME ZONE,
    item_reviews_at TIMESTAMP WITH TIME ZONE,
    item_picture_analyses_at TIMESTAMP WITH TIME ZONE,
    user_value_answers_at TIMESTAMP WITH TIME ZONE,
    user_grades_and_interest_at TIMESTAMP WITH TIME ZONE,
    work_items_at TIMESTAMP WITH TIME ZONE,
    work_authors_and_series_at TIMESTAMP WITH TIME ZONE,
    text_field_vectors_at TIMESTAMP WITH TIME ZONE,
    cast_name_vectors_at TIMESTAMP WITH TIME ZONE,
    set_vectors_at TIMESTAMP WITH TIME ZONE,
    model_field_values_at TIMESTAMP WITH TIME ZONE,
    work_language_at TIMESTAMP WITH TIME ZONE,
    text_manners_at TIMESTAMP WITH TIME ZONE,
    work_field_filling_done TIMESTAMP WITH TIME ZONE,
    work_manner_making_done TIMESTAMP WITH TIME ZONE,
    work_predicting_done TIMESTAMP WITH TIME ZONE
);

-- The values of every filter facet of an item, of its authors and of the site's fandoms, by the facet's filter id, as
-- the user sees them — the site's, the model's kept, the user's word on top —, in their order
CREATE TABLE item_value (
    item_key VARCHAR(400) NOT NULL,
    facet VARCHAR(200) NOT NULL,
    pos INTEGER NOT NULL,
    value_key VARCHAR(1000) NOT NULL
);
CREATE INDEX item_value_key ON item_value (item_key);

-- Every number of an item by the number's id, the user's word on top
CREATE TABLE item_number (
    item_key VARCHAR(400) NOT NULL,
    number_id VARCHAR(200) NOT NULL,
    content DOUBLE PRECISION NOT NULL
);
CREATE INDEX item_number_key ON item_number (item_key);

-- The values the models give an item beyond the site's own, by the facet's key, in their order: kept here alone
CREATE TABLE item_model (
    item_key VARCHAR(400) NOT NULL,
    facet VARCHAR(200) NOT NULL,
    pos INTEGER NOT NULL,
    value_key VARCHAR(1000) NOT NULL
);
CREATE INDEX item_model_key ON item_model (item_key);

-- Every text of an item's own held whole, as the user corrected it, by the text's key
CREATE TABLE item_text (
    item_key VARCHAR(400) NOT NULL,
    text_key VARCHAR(200) NOT NULL,
    content VARCHAR NOT NULL
);
CREATE INDEX item_text_key ON item_text (item_key);

-- The dates of the index and the facts its stages tell (worklist.StageTimes): a date of what a stage did or a source
-- requires (`dated`), or a fact told by a word — the encoder the vectors were made by (`content`); kept with the
-- transaction of what it tells of
CREATE TABLE list_mark (
    name VARCHAR(400) NOT NULL PRIMARY KEY,
    content VARCHAR(400),
    dated TIMESTAMP WITH TIME ZONE
);
INSERT INTO list_mark (name, content) VALUES ('formula:capped', '1');

-- What a writing sets of many items at once — the sweep of a stage, the date of what a stage made, the values of their
-- works —: appended here and set by one statement, emptied as it is (a statement an item took a million of them)
CREATE TABLE pending_date (
    item_key VARCHAR(400) NOT NULL,
    content TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE TABLE pending_values (
    item_key VARCHAR(400) NOT NULL,
    graded BOOLEAN NOT NULL,
    rated_at TIMESTAMP WITH TIME ZONE,
    prediction DOUBLE PRECISION,
    interest DOUBLE PRECISION,
    model_interest DOUBLE PRECISION,
    expected DOUBLE PRECISION
);
