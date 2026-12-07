Feature: The comparisons on the page of the models: measured, kept, begun anew after a stop, a failure told why
  The user compares the plugins of a model on the page of the models — the methods of a field, the scorers of the
  grades, the plugins of the pairs of works —, or the ways a site's fandom is read; the comparison is begun at once,
  every plugin waiting, and the queue reads what they are measured on — a field's methods, the works the user answered
  the field on — and measures each. A field the site has not, or a site there is not, is refused. When the reading
  fails — the database answering an error, as of a table renamed by whoever fixes the data by hand while the
  application runs — the comparison ends all the same, every plugin not measured shown failed telling the database's
  word, and the comparison of the ways likewise. Every table renamed is named back after its scenario. The comparison
  last started is kept in the model database of its type as the page shows it, written after every plugin measured;
  one a stop left under way is begun anew at the next start.

  Background:
    # Nothing else of the queue left to read the table while it is renamed
    Given the background has run

  Scenario: The methods of a field compared while the user's answers can not be read are shown failed, telling why
    Given the table "WORK_FACET_CORRECTION" of "dictionaries" is renamed by hand
    When the user presses on the page of the models of "books":
      | press               | of           |
      | compare the methods | tags of site |
    And the background has run
    Then the page of the models of "books" shows the comparison of "the methods of tags of site":
      | ended     | yes                                      |
      | every one | failed, telling of WORK_FACET_CORRECTION |

  Scenario: The scorers of the grades compared while the grades can not be read are shown failed, telling why
    Given the table "WORK_RATING" of "dictionaries" is renamed by hand
    When the user presses on the page of the models of "worded":
      | press               | of     |
      | compare the scorers | grades |
    And the background has run
    Then the page of the models of "worded" shows the comparison of "the scorers of the grades":
      | ended     | yes                            |
      | every one | failed, telling of WORK_RATING |

  Scenario: The plugins of the pairs compared while the pairs can not be read are shown failed, telling why
    Given the table "duplicate_candidate" of "penned/work_duplicates" is renamed by hand
    When the user compares the plugins of the pairs of "penned"
    Then the page of the models of "penned" shows the comparison of "the plugins of the pairs":
      | ended     | yes                                    |
      | every one | failed, telling of duplicate_candidate |

  Scenario: The ways a site's fandom is read compared while the fandoms can not be read end failed, telling why
    Given the table "FANDOM" of "dictionaries" is renamed by hand
    When the user compares the ways a site's fandom is read
    Then the page of the models of "the universes' type" shows the comparison of "the ways a site's fandom is read":
      | ended            | yes    |
      | plugins          | none   |
      | failure tells of | FANDOM |

  Scenario: A comparison a stop left under way is begun anew at the start, measured and kept
    Given the comparison of the scorers of the grades of "worded" a stop left under way
    When the application starts again
    Then the page of the models of "worded" shows the comparison of "the scorers of the grades":
      | begun after the stop | yes  |
      | ended                | yes  |
      | every one            | done |

  Scenario: A field's methods are compared in the queue on the works the user answered it on, each measured or failed
    Given the site "comparesite" has 8 works of each of:
      | work  | title   | tags       | annotation |
      | cmpa# | Tide a# | land,farms | land #     |
      | cmpb# | Tide b# | sea,ships  | sea #      |
    And the user answers on 8 works of each of "comparesite":
      | work  | field | value | answer |
      | cmpa# | tags  | land  | yes    |
      | cmpb# | tags  | sea   | yes    |
    When the user presses on the page of the models of "books":
      | press               | of                  |
      | compare the methods | tags of comparesite |
    Then the page of the models of "books" shows the comparison of "the methods of tags of comparesite":
      | ended              | no                                         |
      | begun at the press | yes                                        |
      | plugins            | counting, bilinear-2, knn-1, naive-bayes-1 |
      | every one          | waiting                                    |
    When the background has run
    Then the page of the models of "books" shows the comparison of "the methods of tags of comparesite":
      | ended              | yes                                        |
      | begun at the press | yes                                        |
      | works              | 16                                         |
      | plugins            | counting, bilinear-2, knn-1, naive-bayes-1 |
      | every one          | done or failed                             |
      | bilinear-2         | measured                                   |
      | naive-bayes-1      | measured                                   |

  Scenario: A field the site has not, or a site there is not, is refused a comparison
    Then the page of the models of "books" refuses:
      | press                              | of                           | status | words                       |
      | compare the methods                | no-such-facet of comparesite | 404    | standard:error.noField      |
      | compare the methods                | tags of nowhere              | 404    | standard:error.noSuchSource |
      | show the comparison of the methods | no-such-facet of comparesite | 404    | standard:error.noField      |
