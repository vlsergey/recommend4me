@ci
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
    When the user looks for the duplicates of the works of "penned"
    Then the duplicates of "penned" chosen "open, by the formula" show:
      | first          | second         |
      | dp1 of penneda | dp2 of pennedb |
    And the work "dp1" of "penneda" is paired with the work "dp2" of "pennedb"
    When the user chooses the plugin "pairwise-logistic" for the pairs of works of "penned"
    Then choosing the plugin "no-such-plugin" for the pairs of works of "penned" is refused
    When the user has the models of the pairs of works of "penned" fitted again
    And the user chooses back the plugin the pairs of works of "penned" had

  Scenario: Of a pair of works by two authors, how close the authors are by their works is told
    Given the site "penneda" has the works:
      | work | title               | authors        |
      | dp3  | Golden sea of tides | dp-kim:Kim Sol |
    And the site "pennedb" has the works:
      | work | title               | authors       |
      | dp4  | Golden sea of tides | dp-lee:Lee Bo |
    When the user looks for the duplicates of the works of "penned"
    Then the pairs of works of "penned" show:
      | first          | second         | same author |
      | dp3 of penneda | dp4 of pennedb | no          |
    And the pair of works "dp3 of penneda" and "dp4 of pennedb" of "penned" shows side by side:
      | field   | first   | second | compared by         |
      | authors | Kim Sol | Lee Bo | author kin, letters |

  Scenario: The fandoms the sites give two works are compared by their letters, read as the works are
    Given the site "penneda" has the works:
      | work | title        | fandoms                   | authors        |
      | dp5  | Iron harbour | harbour saga:Harbour Saga | dp-ivy:Ivy Ash |
    And the site "pennedb" has the works:
      | work | title        | fandoms                   | authors          |
      | dp6  | Iron harbour | harbour saga:Harbour Saga | dp-ivy-a:Ivy Ash |
    When the user looks for the duplicates of the works of "penned"
    Then the duplicates of "penned" chosen "open, by the formula" show:
      | first          | second         |
      | dp5 of penneda | dp6 of pennedb |
    And the pair of works "dp5 of penneda" and "dp6 of pennedb" of "penned" shows side by side:
      | field       | first        | second       | compared by   |
      | siteFandoms | Harbour Saga | Harbour Saga | letters alike |

  Scenario: The chances of the pairs told by the scorer chosen, learnt of the pairs said one work and those said not
    Given the site "penneda" has the works:
      | work  | title        | authors               |
      | dps1  | Amber coast  | dps1-au:Author dps1   |
      | dps3  | Copper hills | dps3-au:Author dps3   |
      | dps5  | Ivory gate   | dps5-au:Author dps5   |
      | dps7  | Glass river  | dps7-au:Author dps7   |
      | dps9  | Paper moon   | dps9-au:Author dps9   |
      | dps11 | Velvet night | dps11-au:Author dps11 |
    And the site "pennedb" has the works:
      | work  | title        | authors               |
      | dps2  | Amber coast  | dps2-au:Author dps2   |
      | dps4  | Copper hills | dps4-au:Author dps4   |
      | dps6  | Ivory gate   | dps6-au:Author dps6   |
      | dps8  | Stone garden | dps8-au:Author dps8   |
      | dps10 | Iron bell    | dps10-au:Author dps10 |
      | dps12 | Salt wind    | dps12-au:Author dps12 |
    And the user says of the pairs of works of "penned":
      | first            | second           | word      |
      | dps1 of penneda  | dps2 of pennedb  | SAME      |
      | dps3 of penneda  | dps4 of pennedb  | SAME      |
      | dps5 of penneda  | dps6 of pennedb  | SAME      |
      | dps7 of penneda  | dps8 of pennedb  | DIFFERENT |
      | dps9 of penneda  | dps10 of pennedb | DIFFERENT |
      | dps11 of penneda | dps12 of pennedb | DIFFERENT |
    When the user looks for the duplicates of the works of "penned"
    And the user has the models of the pairs of works of "penned" fitted again
    Then the model of the pairs of works of "penned" shows:
      | plugin        | boosted-trees |
      | plugin chosen | boosted-trees |
      | concordance   | measured      |
      | out of date   | no            |

  Scenario: The lines of the characters the sites give two works are compared by their letters, read of the index
    Given the site "penneda" has the works:
      | work | title         | pairings   | authors        |
      | dp7  | Lantern shore | Mira/Tolan | dp-oak:Oak Fen |
    And the site "pennedb" has the works:
      | work | title         | pairings   | authors          |
      | dp8  | Lantern shore | Mira/Tolan | dp-oak-a:Oak Fen |
    When the user looks for the duplicates of the works of "penned"
    Then the duplicates of "penned" chosen "open, by the formula" show:
      | first          | second         |
      | dp7 of penneda | dp8 of pennedb |
    And the pair of works "dp7 of penneda" and "dp8 of pennedb" of "penned" shows side by side:
      | field        | first      | second     | compared by   |
      | universeLine | Mira/Tolan | Mira/Tolan | letters alike |
