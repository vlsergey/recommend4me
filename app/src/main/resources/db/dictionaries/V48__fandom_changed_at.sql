-- When what a universe is named by last changed - its own name, its sites' fandoms', its entries' - set by the write
-- that forgets its name shown: a name worked out of what was read before it is not kept over the change
ALTER TABLE fandom ADD COLUMN changed_at TIMESTAMP WITH TIME ZONE;
