Feature: The database files read while the application runs
  Every file the application holds open — H2 and DuckDB alike — is listed and read by one query, in a transaction rolled
  back: its columns and its rows as text, at most the limit asked; a statement that is no query refused, nothing
  written.

  Scenario: Every file is listed, the application's own and the DuckDB ones too
    Then the files listed include "dictionaries, app, preferences, books/list, books/work_duplicates, books/authors_duplicates"
    And the files listed include a source's and a type's model

  Scenario: A query answers its columns and its rows as text, at most the limit
    When the query "SELECT 1 AS one, NULL AS nothing" of "dictionaries" is asked
    Then it answers the columns "ONE, NOTHING" and the one row "1, null"
    When the query "SELECT x FROM SYSTEM_RANGE(1, 5)" of "dictionaries" is asked, at most 3 rows
    Then it answers the rows "1, 2, 3", cut at the limit
    When the query "SELECT x FROM SYSTEM_RANGE(1, 3)" of "dictionaries" is asked, at most 3 rows
    Then it answers the rows "1, 2, 3", whole

  Scenario: Nothing is written by a query, a statement that is no query refused
    When the query "CREATE TABLE query_written(x INT)" of "dictionaries" is asked
    Then it is refused
    And the query "SELECT * FROM query_written" of "dictionaries" fails

  Scenario: A query leaves its session with no time limit
    When the query "SELECT 1" of "dictionaries" is asked
    Then the next session the pool of "dictionaries" gives has no time limit

  Scenario: The DuckDB files are queried alike, nothing written by them
    When the query "SELECT count(*) AS items FROM item" of "books/list" is asked
    Then it answers the columns "items"
    And the query "CREATE TABLE query_written(x INT)" of "books/list" fails
    And the query "SELECT * FROM query_written" of "books/list" fails
    And the query "SET threads = 1" of "books/list" fails
    When what the query "SELECT count(*) FROM author_search" of "books/authors_duplicates" answers is noted
    And the query "DELETE FROM author_search" of "books/authors_duplicates" is asked
    Then the query "SELECT count(*) FROM author_search" of "books/authors_duplicates" answers as noted

  Scenario: A file of no such name is not found
    Then a query of "nowhere" is refused: no such file
