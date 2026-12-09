-- WHO MADE A NORMATIVE TAG (docs/tagging.md, section 2a; owner, 2026-12-09: "make an API to create a tag" for the AI
-- agents): none - the owner, or a site whose tag it was made of; else the AI agent that made it, by its name
-- ("ai-notes/<model>"), as the answers on the works and the tags' universes keep it. The owner's word on the tag - its
-- name, its group, its universe, its place among the others, a site's tag or an entry bound to it, ignored or keeping
-- its works out - makes it the owner's.
ALTER TABLE normalized_tag ADD COLUMN said_by VARCHAR(100);
