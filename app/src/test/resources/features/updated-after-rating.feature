@ci
Feature: The date of a work's latest update compared with its standing grade

  Scenario: An update keeps the grade and adds the work to the updated view until graded again
    Given the site "site" has the works:
      | work      | version |
      | datedwork | 1       |
    When the user grades the work "datedwork" of "site" 4
    And the site "site" gives the work "datedwork" at the version "2"
    Then the work "datedwork" of "site" has grade 4 and appears in the views "RATED, ALL"
    When the site "site" updates the work "datedwork" without changing version "2"
    Then the work "datedwork" of "site" has grade 4 and appears in the views "RATED, UPDATED_AFTER_RATING, ALL"
    When the user marks the work "datedwork" of "site" interesting
    And the background has run
    Then the work "datedwork" of "site" has grade 4 and appears in the views "RATED, UPDATED_AFTER_RATING, ALL"
    When the user grades the work "datedwork" of "site" 5
    And the background has run
    Then the work "datedwork" of "site" has grade 5 and appears in the views "RATED, ALL"
    And the work "datedwork" of "site" is graded 5, of the version "1" 4
    When the user takes back the grades of the works "datedwork" of "site"
    And the background has run
    Then the work "datedwork" of "site" has grade 0 and appears in the views "UNRATED, ALL"
