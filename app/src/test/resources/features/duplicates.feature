Feature: The pairs of works the search of the duplicates finds
  The search of the duplicates of a content type pairs the works of two sites that may be one: listed as open pairs on
  the page of the duplicates, and on the screen of each of their works. The way the chances of the pairs are told is a
  plugin the user chooses, and the models of the pairs are fitted again at the user's asking. Of the content type of two
  sites ("penned").

  Scenario: The pairs found are listed open and on each of their works; the way of their chances chosen and fitted
    Given the site "penneda" has the works:
      | work | title            | authors        |
      | dp1  | Silver road home | dp-ray:Ann Ray |
    And the site "pennedb" has the works:
      | work | title            | authors          |
      | dp2  | Silver road home | dp-ray-a:Ann Ray |
    When the user looks for the works' duplicates of "penned"
    Then the open pairs of "penned" list the works "dp1" of "penneda" and "dp2" of "pennedb"
    And the work "dp1" of "penneda" is paired with the work "dp2" of "pennedb"
    When the user chooses the plugin "pairwise-logistic" for the works' pairs of "penned"
    Then a plugin "no-such-plugin" for the works' pairs of "penned" is refused
    When the user has the models of the works' pairs of "penned" fitted again
    And the user chooses back the plugin the works' pairs of "penned" had

  Scenario: Of a pair of works by two authors, how close the authors are by their works is told
    Given the site "penneda" has the works:
      | work | title               | authors        |
      | dp3  | Golden sea of tides | dp-kim:Kim Sol |
    And the site "pennedb" has the works:
      | work | title               | authors       |
      | dp4  | Golden sea of tides | dp-lee:Lee Bo |
    When the user looks for the works' duplicates of "penned"
    Then the window of the pair of "dp3" of "penneda" and "dp4" of "pennedb" of "penned" tells how close their authors are

  Scenario: The fandoms the sites give two works are compared by their letters, read as the works are
    Given the site "penneda" has the works:
      | work | title        | fandoms                   | authors        |
      | dp5  | Iron harbour | harbour saga:Harbour Saga | dp-ivy:Ivy Ash |
    And the site "pennedb" has the works:
      | work | title        | fandoms                   | authors          |
      | dp6  | Iron harbour | harbour saga:Harbour Saga | dp-ivy-a:Ivy Ash |
    When the user looks for the works' duplicates of "penned"
    Then the open pairs of "penned" list the works "dp5" of "penneda" and "dp6" of "pennedb"
    And the window of the pair of "dp5" of "penneda" and "dp6" of "pennedb" of "penned" shows both of the fandom "Harbour Saga"

  Scenario: The chances of the pairs told by the scorer chosen, learnt of the pairs said one work and those said not
    Given the site "penneda" has the works:
      | work | title       | authors             |
      | dps1 | Amber coast | dps1-au:Author dps1 |
    And the site "pennedb" has the works:
      | work | title       | authors             |
      | dps2 | Amber coast | dps2-au:Author dps2 |
    And the site "penneda" has the works:
      | work | title        | authors             |
      | dps3 | Copper hills | dps3-au:Author dps3 |
    And the site "pennedb" has the works:
      | work | title        | authors             |
      | dps4 | Copper hills | dps4-au:Author dps4 |
    And the site "penneda" has the works:
      | work | title      | authors             |
      | dps5 | Ivory gate | dps5-au:Author dps5 |
    And the site "pennedb" has the works:
      | work | title      | authors             |
      | dps6 | Ivory gate | dps6-au:Author dps6 |
    And the site "penneda" has the works:
      | work | title       | authors             |
      | dps7 | Glass river | dps7-au:Author dps7 |
    And the site "pennedb" has the works:
      | work | title        | authors             |
      | dps8 | Stone garden | dps8-au:Author dps8 |
    And the site "penneda" has the works:
      | work | title      | authors             |
      | dps9 | Paper moon | dps9-au:Author dps9 |
    And the site "pennedb" has the works:
      | work  | title     | authors               |
      | dps10 | Iron bell | dps10-au:Author dps10 |
    And the site "penneda" has the works:
      | work  | title        | authors               |
      | dps11 | Velvet night | dps11-au:Author dps11 |
    And the site "pennedb" has the works:
      | work  | title     | authors               |
      | dps12 | Salt wind | dps12-au:Author dps12 |
    And the user says the work "dps1" of "penneda" and the work "dps2" of "pennedb" of "penned" are one work
    And the user says the work "dps3" of "penneda" and the work "dps4" of "pennedb" of "penned" are one work
    And the user says the work "dps5" of "penneda" and the work "dps6" of "pennedb" of "penned" are one work
    And the user says the work "dps7" of "penneda" and the work "dps8" of "pennedb" of "penned" are different
    And the user says the work "dps9" of "penneda" and the work "dps10" of "pennedb" of "penned" are different
    And the user says the work "dps11" of "penneda" and the work "dps12" of "pennedb" of "penned" are different
    When the user looks for the works' duplicates of "penned"
    And the user has the models of the works' pairs of "penned" fitted again
    Then the chances of the works' pairs of "penned" are told by the scorer chosen, of a concordance measured

  Scenario: The lines of the characters the sites give two works are compared by their letters, read of the index
    Given the site "penneda" has the works:
      | work | title         | pairings   | authors        |
      | dp7  | Lantern shore | Mira/Tolan | dp-oak:Oak Fen |
    And the site "pennedb" has the works:
      | work | title         | pairings   | authors          |
      | dp8  | Lantern shore | Mira/Tolan | dp-oak-a:Oak Fen |
    When the user looks for the works' duplicates of "penned"
    Then the open pairs of "penned" list the works "dp7" of "penneda" and "dp8" of "pennedb"
    And the window of the pair of "dp7" of "penneda" and "dp8" of "pennedb" of "penned" shows both of the pairings "Mira/Tolan" alike by their letters
