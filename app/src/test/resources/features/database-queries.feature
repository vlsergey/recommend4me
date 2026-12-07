Feature: The database files read while the application runs
  Every file the application holds open — H2 and DuckDB alike — is listed on the screen of the database and read by one
  query, in a transaction rolled back: its columns and its rows as text, at most the limit asked; a statement that is
  no query refused, nothing written; a file of no such name not found.

  Scenario: Every file is listed, the application's own and the DuckDB ones too; one of no such name is not found
    Then the screen of the database lists the files:
      | file                     | listed |
      | dictionaries             | yes    |
      | app                      | yes    |
      | preferences              | yes    |
      | books/list               | yes    |
      | books/work_duplicates    | yes    |
      | books/authors_duplicates | yes    |
      | */source                 | yes    |
      | */model                  | yes    |
      | nowhere                  | no     |

  Scenario: A query answers its columns and its rows as text, at most the limit
    Then the query "SELECT 1 AS one, NULL AS nothing" of "dictionaries" answers:
      | ONE | NOTHING |
      | 1   | null    |
    And the query "SELECT x FROM SYSTEM_RANGE(1, 5)" of "dictionaries", at most 3 rows, answers cut at the limit:
      | X |
      | 1 |
      | 2 |
      | 3 |
    And the query "SELECT x FROM SYSTEM_RANGE(1, 3)" of "dictionaries", at most 3 rows, answers:
      | X |
      | 1 |
      | 2 |
      | 3 |

  Scenario: Nothing is written by a query, a statement that is no query refused, of H2 and of DuckDB alike
    Then the database refuses the queries, nothing written:
      | file                     | query                             | table         |
      | dictionaries             | CREATE TABLE query_written(x INT) | query_written |
      | books/list               | CREATE TABLE query_written(x INT) | query_written |
      | books/list               | SET threads = 1                   |               |
      | books/authors_duplicates | DELETE FROM author_search         | author_search |
    And the query "SELECT count(*) > -1 AS items FROM item" of "books/list" answers:
      | items |
      | true  |

  Scenario: A query leaves its session with no time limit
    Then the query "SELECT 1" of "dictionaries" answers "1"
    And the next session the pool of "dictionaries" gives has no time limit
