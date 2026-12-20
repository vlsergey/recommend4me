-- Keep the original answers, including ambiguous names, without tying them to live dictionary entries.
CREATE TABLE character_mark_history AS
SELECT m.*, COALESCE(NULLIF(TRIM(t.name), ''), s.calculated_name) AS old_name
FROM work_character_mark m JOIN normalized_tag t ON t.id = m.tag
LEFT JOIN tag_stat s ON s.tag = m.tag;

DROP TABLE work_character_mark;
CREATE TABLE work_character_mark (
    work BIGINT NOT NULL,
    facet VARCHAR(100) NOT NULL,
    value_key VARCHAR(500) NOT NULL,
    mark_kind VARCHAR(8) NOT NULL,
    mark_code VARCHAR(8) NOT NULL,
    said_by VARCHAR(100),
    marked_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (work, facet, value_key, mark_kind),
    CONSTRAINT work_character_mark_answer FOREIGN KEY (work, facet, value_key)
        REFERENCES work_facet_correction (work, facet, value_key),
    CONSTRAINT character_mark_codes CHECK (
        (mark_kind = 'sex' AND mark_code IN ('male', 'female')) OR
        (mark_kind = 'role' AND mark_code IN ('alpha', 'beta', 'omega'))
    )
);

-- Prefer the owner's answer, then the latest, within each kind.
INSERT INTO work_character_mark (work, facet, value_key, mark_kind, mark_code, said_by, marked_at)
SELECT work, facet, value_key, kind, code, said_by, marked_at FROM (
    SELECT classified.*, ROW_NUMBER() OVER (
        PARTITION BY work, facet, value_key, kind
        ORDER BY said_by IS NULL DESC, marked_at DESC, tag
    ) AS position_in_kind FROM (
        SELECT decoded.*, CASE WHEN code IN ('male','female') THEN 'sex' ELSE 'role' END AS kind FROM (
            SELECT h.*, CASE
                WHEN LOWER(TRIM(old_name)) IN ('male','мужской','мужчина','парень') THEN 'male'
                WHEN LOWER(TRIM(old_name)) IN ('female','женский','женщина','девушка') THEN 'female'
                WHEN LOWER(TRIM(old_name)) IN ('alpha','альфа') THEN 'alpha'
                WHEN LOWER(TRIM(old_name)) IN ('beta','бета') THEN 'beta'
                WHEN LOWER(TRIM(old_name)) IN ('omega','омега') THEN 'omega'
            END AS code FROM character_mark_history h
        ) decoded WHERE code IS NOT NULL
    ) classified
) ranked WHERE position_in_kind = 1;
