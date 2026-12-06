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
    When the user says the work "sl1" of "penneda" and the work "sl4" of "pennedb" of "penned" are one work
    Then the series "Starlanes" of "penned" has on "penneda" 2 works alone of 3
    And the series "Starlanes" of "penned" has on "pennedb" 1 work alone of 2
    And the series "Starlanes" of "penned" is listed of 2 sites with works alone, not of 3
    When the user says the work "sl2" of "penneda" and the work "sl5" of "pennedb" of "penned" are one work
    Then the series "Starlanes" of "penned" has on "penneda" 1 work alone of 3
    And the series "Starlanes" of "penned" has on "pennedb" 0 works alone of 2
    And the series "Starlanes" of "penned" is listed of 1 site with works alone, not of 2
    # The works of a series are of one series to the search of the duplicates, by the series of the sites alone
    When the user looks for the works' duplicates of "penned"
    Then the word on the works "sl1" of "penneda" and "sl3" of "penneda" of "penned" is "SERIES"

  Scenario: Two works the user says are of one series are a series, and a work taken out leaves it
    Given the extension sends the works of "penneda":
      | work |
      | us1  |
      | us2  |
    When the user says the work "us1" of "penneda" and the work "us2" of "penneda" of "penned" are of one series
    Then the series of the work "us1" of "penneda" of "penned" has the works "us1,us2"
    When the user takes the work "us2" of "penneda" of "penned" out of its series
    Then the work "us1" of "penneda" of "penned" is of no series

  Scenario: A work said to be a part of another is of one series with it, and the word taken back parts them
    A part — both works finished, one holding a part of the other's text — is of one cycle with the whole (owner,
    2026-12-03: "a part is to be counted one cycle"): the two are put in one series, the word "part" kept.
    Given the extension sends the works of "penneda":
      | work |
      | pt1  |
      | pt2  |
    When the user says the work "pt1" of "penneda" is a part of the work "pt2" of "penneda" of "penned"
    Then the series of the work "pt1" of "penneda" of "penned" has the works "pt1,pt2"
    And the word on the works "pt1" of "penneda" and "pt2" of "penneda" of "penned" is "PARTIAL"
    When the user takes back the word on the works "pt1" of "penneda" and "pt2" of "penneda" of "penned"
    Then the work "pt1" of "penneda" of "penned" is of no series
    And the works "pt1" of "penneda" and "pt2" of "penneda" of "penned" have no word
