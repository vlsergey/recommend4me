-- The vectors of the short texts and of the values' names found by their encoder: those of an encoder no longer in use
-- found and dropped by the background (OtherEncoderVectors) - each a walk of the whole table before
CREATE INDEX phrase_vector_by_encoder ON phrase_vector(encoder);
CREATE INDEX facet_value_vector_by_encoder ON facet_value_vector(encoder);
