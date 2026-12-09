-- A statement rules values out as well as it says them (docs/tagging.md, section 2a): of a value the matcher found it
-- says, the work has it (the user's yes); of one it found the statement rules out, the work has it not (the user's no),
-- and why. Every value matched before is one said.
ALTER TABLE work_statement_value ADD COLUMN has BOOLEAN DEFAULT TRUE NOT NULL;
ALTER TABLE work_statement_value ADD COLUMN why VARCHAR(10000);
