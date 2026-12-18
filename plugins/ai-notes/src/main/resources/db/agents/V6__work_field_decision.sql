-- A completed field can have no statements. The completion date identifies the actual mark in the dictionaries.
CREATE TABLE work_field_decision (
    work BIGINT NOT NULL,
    facet VARCHAR(100) NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    decision BIGINT NOT NULL,
    CONSTRAINT work_field_decision_mark PRIMARY KEY (work, facet, completed_at),
    CONSTRAINT work_field_decision_entry FOREIGN KEY (decision) REFERENCES agent_decision(id)
);
