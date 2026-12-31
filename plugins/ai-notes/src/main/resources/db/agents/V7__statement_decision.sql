-- A decision can name several statements. The journal survives deletion of the statements it names.
CREATE TABLE statement_decision (
    statement BIGINT NOT NULL,
    decision BIGINT NOT NULL,
    CONSTRAINT statement_decision_pair PRIMARY KEY (statement, decision),
    CONSTRAINT statement_decision_entry FOREIGN KEY (decision) REFERENCES agent_decision(id)
);
