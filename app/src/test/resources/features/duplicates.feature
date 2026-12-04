Feature: The pairs of works the search of the duplicates finds
  The search of the duplicates of a content type pairs the works of two sites that may be one: listed as open pairs on
  the page of the duplicates, and on the screen of each of their works. The way the chances of the pairs are told is a
  plugin the user chooses, and the models of the pairs are fitted again at the user's asking. Of the content type of two
  sites ("penned").

  Scenario: The pairs found are listed open and on each of their works; the way of their chances chosen and fitted
    Given the site "penneda" has the work "dp1" titled "Silver road home" by the author "dp-ray" named "Ann Ray"
    And the site "pennedb" has the work "dp2" titled "Silver road home" by the author "dp-ray-a" named "Ann Ray"
    When the user looks for the works' duplicates of "penned"
    Then the open pairs of "penned" list the works "dp1" of "penneda" and "dp2" of "pennedb"
    And the work "dp1" of "penneda" is paired with the work "dp2" of "pennedb"
    When the user chooses the plugin "pairwise-logistic" for the works' pairs of "penned"
    Then a plugin "no-such-plugin" for the works' pairs of "penned" is refused
    When the user has the models of the works' pairs of "penned" fitted again
    And the user chooses back the plugin the works' pairs of "penned" had

  Scenario: Of a pair of works by two authors, how close the authors are by their works is told
    Given the site "penneda" has the work "dp3" titled "Golden sea of tides" by the author "dp-kim" named "Kim Sol"
    And the site "pennedb" has the work "dp4" titled "Golden sea of tides" by the author "dp-lee" named "Lee Bo"
    When the user looks for the works' duplicates of "penned"
    Then the window of the pair of "dp3" of "penneda" and "dp4" of "pennedb" of "penned" tells how close their authors are

  Scenario: The fandoms the sites give two works are compared by their letters, read as the works are
    Given the site "penneda" has the work "dp5" titled "Iron harbour" by the author "dp-ivy" named "Ivy Ash" of the fandom "Harbour Saga"
    And the site "pennedb" has the work "dp6" titled "Iron harbour" by the author "dp-ivy-a" named "Ivy Ash" of the fandom "Harbour Saga"
    When the user looks for the works' duplicates of "penned"
    Then the open pairs of "penned" list the works "dp5" of "penneda" and "dp6" of "pennedb"
    And the window of the pair of "dp5" of "penneda" and "dp6" of "pennedb" of "penned" shows both of the fandom "Harbour Saga"

  Scenario: The chances of the pairs told by the scorer chosen, learnt of the pairs said one work and those said not
    Given the site "penneda" has the work "dps1" titled "Amber coast" by the author "dps1-au" named "Author dps1"
    And the site "pennedb" has the work "dps2" titled "Amber coast" by the author "dps2-au" named "Author dps2"
    And the site "penneda" has the work "dps3" titled "Copper hills" by the author "dps3-au" named "Author dps3"
    And the site "pennedb" has the work "dps4" titled "Copper hills" by the author "dps4-au" named "Author dps4"
    And the site "penneda" has the work "dps5" titled "Ivory gate" by the author "dps5-au" named "Author dps5"
    And the site "pennedb" has the work "dps6" titled "Ivory gate" by the author "dps6-au" named "Author dps6"
    And the site "penneda" has the work "dps7" titled "Glass river" by the author "dps7-au" named "Author dps7"
    And the site "pennedb" has the work "dps8" titled "Stone garden" by the author "dps8-au" named "Author dps8"
    And the site "penneda" has the work "dps9" titled "Paper moon" by the author "dps9-au" named "Author dps9"
    And the site "pennedb" has the work "dps10" titled "Iron bell" by the author "dps10-au" named "Author dps10"
    And the site "penneda" has the work "dps11" titled "Velvet night" by the author "dps11-au" named "Author dps11"
    And the site "pennedb" has the work "dps12" titled "Salt wind" by the author "dps12-au" named "Author dps12"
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
    Given the site "penneda" has the work "dp7" titled "Lantern shore" by the author "dp-oak" named "Oak Fen" of the pairings "Mira/Tolan"
    And the site "pennedb" has the work "dp8" titled "Lantern shore" by the author "dp-oak-a" named "Oak Fen" of the pairings "Mira/Tolan"
    When the user looks for the works' duplicates of "penned"
    Then the open pairs of "penned" list the works "dp7" of "penneda" and "dp8" of "pennedb"
    And the window of the pair of "dp7" of "penneda" and "dp8" of "pennedb" of "penned" shows both of the pairings "Mira/Tolan" alike by their letters
