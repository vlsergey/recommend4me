-- One durable date per dictionary. The journal of individual values is pruned after relisting.
-- An upgrade changes no dictionary and leaves every existing model current.
CREATE TABLE dictionary_date (
    dictionary VARCHAR(200) PRIMARY KEY,
    changed_at TIMESTAMP WITH TIME ZONE NOT NULL
);
