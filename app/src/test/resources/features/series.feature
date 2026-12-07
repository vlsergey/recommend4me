@ci
Feature: The series of the sites and their works of a site alone
  A normalized series is made of the series of the sites that share a work. Of every series of a site in it, the list
  of the series tells how many works it has and how many of them no other site has an item of — "AT (1/5)" — and it is
  filtered by how many sites of a series have such works of their own: where a work of the series waits to be found on
  the other sites. Of the content type of two sites ("penned").

  Scenario: A series' sites tell their works alone, and the list is filtered by how many sites have them
    Given the site "penneda" has the works:
      | work | title          | series    |
      | sl1  | Starlanes, sl1 | Starlanes |
      | sl2  | Starlanes, sl2 | Starlanes |
      | sl3  | Starlanes, sl3 | Starlanes |
    And the site "pennedb" has the works:
      | work | title          | series    |
      | sl4  | Starlanes, sl4 | Starlanes |
      | sl5  | Starlanes, sl5 | Starlanes |
    When the user says of the pairs of works of "penned":
      | first          | second         | word |
      | sl1 of penneda | sl4 of pennedb | SAME |
    Then the series "Starlanes" of "penned" is listed of the sites:
      | site    | works | alone |
      | penneda | 3     | 2     |
      | pennedb | 2     | 1     |
    And the series "Starlanes" of "penned" is listed of 2 sites with works alone, not of 3
    When the user says of the pairs of works of "penned":
      | first          | second         | word |
      | sl2 of penneda | sl5 of pennedb | SAME |
    Then the series "Starlanes" of "penned" is listed of the sites:
      | site    | works | alone |
      | penneda | 3     | 1     |
      | pennedb | 2     | 0     |
    And the series "Starlanes" of "penned" is listed of 1 site with works alone, not of 2
    # The works of a series are of one series to the search of the duplicates, by the series of the sites alone
    When the user looks for the duplicates of the works of "penned"
    Then the pairs of works of "penned" show:
      | first          | second         | word                 |
      | sl1 of penneda | sl3 of penneda | SERIES by the series |

  Scenario: Two works the user says are of one series are a series, and a work taken out leaves it
    Given the extension sends the works of "penneda":
      | work |
      | us1  |
      | us2  |
    When the user says of the pairs of works of "penned":
      | first          | second         | word   |
      | us1 of penneda | us2 of penneda | SERIES |
    Then the series of the work "us1" of "penneda" of "penned" has the works "us1,us2"
    When the user takes the work "us2" of "penneda" of "penned" out of its series
    Then the screen of the work "us1" of "penneda" shows no series

  Scenario: A work said to be a part of another is of one series with it, and the word taken back parts them
    A part — both works finished, one holding a part of the other's text — is of one cycle with the whole (owner,
    2026-12-03: "a part is to be counted one cycle"): the two are put in one series, the word "part" kept.
    Given the extension sends the works of "penneda":
      | work |
      | pt1  |
      | pt2  |
    When the user says of the pairs of works of "penned":
      | first          | second         | word    |
      | pt1 of penneda | pt2 of penneda | PARTIAL |
    Then the series of the work "pt1" of "penneda" of "penned" has the works "pt1,pt2"
    And the pairs of works of "penned" show:
      | first          | second         | word    |
      | pt1 of penneda | pt2 of penneda | PARTIAL |
    When the user says of the pairs of works of "penned":
      | first          | second         | word       |
      | pt1 of penneda | pt2 of penneda | taken back |
    Then the screen of the work "pt1" of "penneda" shows no series
    And the pairs of works of "penned" show:
      | first          | second         | word |
      | pt1 of penneda | pt2 of penneda | none |
