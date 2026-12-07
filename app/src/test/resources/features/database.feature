Feature: A statement that writes, run on a database file while the application runs
  Whoever fixes the data by hand — the owner, an agent the owner asked — runs one statement on a database file the
  application holds open, committed once it ran, and is told how many rows it wrote; a statement that fails writes
  nothing (owner, 2026-12-03: "a utility handle for running arbitrary SQL without stopping the application").

  Scenario: A statement is committed and tells its rows; one that fails writes nothing
    When the statement "CREATE TABLE written_by_hand(x INT)" is run on "dictionaries"
    And the statement "INSERT INTO written_by_hand VALUES (1), (2)" is run on "dictionaries"
    Then the screen of the database tells "2 rows written"
    And the query "SELECT count(*) FROM written_by_hand" of "dictionaries" answers "2"
    When the statement "INSERT INTO written_by_hand VALUES ('not a number')" is run on "dictionaries"
    Then the screen of the database tells "an error"
    And the query "SELECT count(*) FROM written_by_hand" of "dictionaries" answers "2"
    When the statement "DROP TABLE written_by_hand" is run on "dictionaries"
    Then the query "SELECT count(*) FROM written_by_hand" of "dictionaries" fails
