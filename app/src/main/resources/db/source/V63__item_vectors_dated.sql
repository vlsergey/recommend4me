-- The date an item's vectors last changed, set as a vector of its texts is written or dropped
-- (textvector.TextVectorRepository): what the index of the list tells by whether a document holds the vectors its
-- source keeps, not by the vectors themselves (worklist.ListVectors). Filled by V64.
ALTER TABLE item ADD COLUMN vectors_at TIMESTAMP WITH TIME ZONE;
