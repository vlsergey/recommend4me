Feature: The comparisons on the page of the models: kept, begun anew after a stop, a reading failed told why
  The user compares the plugins of a model on the page of the models — the methods of a field, the scorers of the
  grades, the plugins of the pairs of works —, or the ways a site's fandom is read; the queue reads what they are
  measured on and measures each. When the reading fails — the database answering an error, as of a table renamed by
  whoever fixes the data by hand while the application runs — the comparison ends all the same, every plugin not
  measured shown failed telling the database's word, and the comparison of the ways likewise. Every table renamed is
  named back after its scenario. The comparison last started is kept in the model database of its type as the page
  shows it, written after every plugin measured; one a stop left under way is begun anew at the next start.

  Background:
    # Nothing else of the queue left to read the table while it is renamed
    Given the background has run

  Scenario: The methods of a field compared while the user's answers can not be read are shown failed, telling why
    Given the table "WORK_FACET_CORRECTION" of "dictionaries" is renamed by hand
    When the user compares the methods of the field "tags" of "site"
    Then every method of the field "tags" of "site" failed, telling of the table "WORK_FACET_CORRECTION"

  Scenario: The scorers of the grades compared while the grades can not be read are shown failed, telling why
    Given the table "WORK_RATING" of "dictionaries" is renamed by hand
    When the user compares the scorers of the grades of "worded"
    Then every scorer of the grades of "worded" failed, telling of the table "WORK_RATING"

  Scenario: The plugins of the pairs compared while the pairs can not be read are shown failed, telling why
    Given the table "duplicate_candidate" of "penned/work_duplicates" is renamed by hand
    When the user compares the plugins of the pairs of "penned"
    Then every plugin of the pairs of "penned" failed, telling of the table "duplicate_candidate"

  Scenario: The ways a site's fandom is read compared while the fandoms can not be read end failed, telling why
    Given the table "FANDOM" of "dictionaries" is renamed by hand
    When the user compares the ways a site's fandom is read
    Then the comparison of the ways a site's fandom is read failed, telling of the table "FANDOM"

  Scenario: A comparison a stop left under way is begun anew at the start, measured and kept
    Given the comparison of the scorers of the grades of "worded" a stop left under way
    When the application starts again
    Then the scorers of the grades of "worded" were compared anew, every one measured, the comparison kept
