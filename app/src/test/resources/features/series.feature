Feature: The series of the sites and their works of a site alone
  A normalized series is made of the series of the sites that share a work. Of every series of a site in it, the list
  of the series tells how many works it has and how many of them no other site has an item of — "AT (1/5)" — and it is
  filtered by how many sites of a series have such works of their own: where a work of the series waits to be found on
  the other sites. Of the content type of two sites ("penned").

  Scenario: A series' sites tell their works alone, and the list is filtered by how many sites have them
    Given the site "penneda" has the works "sl1,sl2,sl3" of the series "Starlanes"
    And the site "pennedb" has the works "sl4,sl5" of the series "Starlanes"
    When the user says the work "sl1" of "penneda" and the work "sl4" of "pennedb" of "penned" are one work
    Then the series "Starlanes" of "penned" has on "penneda" 2 works alone of 3
    And the series "Starlanes" of "penned" has on "pennedb" 1 work alone of 2
    And the series "Starlanes" of "penned" is listed of 2 sites with works alone, not of 3
    When the user says the work "sl2" of "penneda" and the work "sl5" of "pennedb" of "penned" are one work
    Then the series "Starlanes" of "penned" has on "penneda" 1 work alone of 3
    And the series "Starlanes" of "penned" has on "pennedb" 0 works alone of 2
    And the series "Starlanes" of "penned" is listed of 1 site with works alone, not of 2
