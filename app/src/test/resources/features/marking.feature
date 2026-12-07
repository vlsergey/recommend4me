Feature: The marking of the application's values, value by value
  Of one value of a facet the application works out — a tag, a character, a pairing — the works that have it are
  listed to mark, their cards read apart: each with a link to every other item of its work. Of the content type of two
  sites ("penned").

  Scenario: The card of a work of two sites to mark links to its other site's item
    Given the site "penneda" has the works:
      | work | title            | authors         |
      | mk1  | Lanterns at dusk | mk-ira:Ira Lamp |
    And the site "pennedb" has the works:
      | work | title            | authors           |
      | mk2  | Lanterns at dusk | mk-ira-l:Ira Lamp |
    And the user says the work "mk1" of "penneda" and the work "mk2" of "pennedb" of "penned" are one work
    Then the cards to mark by the tags "lanterns" show the works of "penneda":
      | work | linked to       |
      | mk1  | mk2 of pennedb  |
