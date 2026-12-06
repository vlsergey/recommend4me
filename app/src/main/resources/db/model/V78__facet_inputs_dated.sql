-- A facet's model keeps the dates it is judged current by (#22; owner, 2026-11-27: "every task that has inputs
-- remembers the date of the inputs it was run for"): inputs_at - up to when the model holds every input it reads, set
-- as a pass over the facet ends, none of a model to be fitted again; answered_at - when the user's word on the facet
-- last changed, set by every answer and every answer taken back. A model of none of inputs_at, as every one kept
-- before, is fitted at the next pass over its source.
ALTER TABLE facet_suggester ADD COLUMN inputs_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE facet_suggester ADD COLUMN answered_at TIMESTAMP WITH TIME ZONE;
