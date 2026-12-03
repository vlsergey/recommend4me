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
