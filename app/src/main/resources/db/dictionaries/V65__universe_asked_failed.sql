-- An entry of a catalogue its catalogue did not answer of, asked again after a start (#16): when it failed and why,
-- asked again a day after it, never at every start; cleared as it is read
ALTER TABLE universe ADD COLUMN failed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE universe ADD COLUMN failure VARCHAR(2000);
