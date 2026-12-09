Feature: A character found by its name as a site spells it
  The Russian fan sites name the characters of anime as the fans spell Japanese ("Наруто Узумаки", "Орочимару"),
  Wikidata by Polivanov's system ("Наруто Удзумаки", "Оротимару"): the search of the field of the characters — a site's
  word pressed types it there — finds a character by either spelling, its family name before the given one or after,
  on the work's screen and on the site's page alike. Only finds more: an ordinary name is found as it was.

  Scenario: The search of the characters, typed as a site spells a name, offers the character Wikidata names otherwise
    Given the user adds the universe "U5" of "fake"
    And the extension sends the works of "site":
      | work | title       |
      | sp1  | The village |
    And the user answers on the works "sp1" of "site":
      | field    | value      | answer |
      | universe | U5 of fake | yes    |
    Then the search of the characters of the work "sp1" of "site" offers, here and there:
      | typed           | offered         |
      | Наруто Узумаки  | Наруто Удзумаки |
      | Узумаки Наруто  | Наруто Удзумаки |
      | Наруто Удзумаки | Наруто Удзумаки |
      | Орочимару       | Оротимару       |
      | Оротимару       | Оротимару       |
      | сакура          | Сакура Харуно   |
