Feature: An original given a universe has its characters to choose
  A work its site says is an original, never marked by the user, given a universe whose characters are read: the
  characters of the universe are then to be chosen on its screen and on the site's page alike - the model's chances of
  them by the rest of the work, and every one of them to be found by its name in the field of the characters. The
  characters learnt by the bilinear suggester, as the application's own, of a site of its own ("originalsite"): its
  models of its own works.

  @ci
  Scenario: An original given a universe has its characters to choose, by their chances and by their names
    Given the fields of the site "originalsite" are learnt by "bilinear-2"
    And the site "originalsite" has 12 works of the universe "U2" of "fake" and as many of none, of half of them the user saying the characters "fake:C1, fake:C2" and no other
    When the site "originalsite" gives the work "o1" as an original
    Then the work "o1" of "originalsite" is marked by nothing, an original by its site, not of that universe by the model
    When the user says the work "o1" of "originalsite" is of that universe
    Then the characters "fake:C1, fake:C2" of that universe are to choose for the work "o1" of "originalsite", here and there
    When the background has run
    Then the characters "fake:C1, fake:C2" of that universe are to choose for the work "o1" of "originalsite", here and there

  @ci
  Scenario: An original given a universe its characters were merged into has them to choose
    Given the fields of the site "originalsite" are learnt by "bilinear-2"
    And the site "originalsite" has 12 works of the universe "U2" of "fake" and as many of none, of half of them the user saying the characters "fake:C1, fake:C2" and no other
    When the site "originalsite" gives the work "f1" of its fandom "fleet" named "Fleet"
    And that universe is merged into the universe drafted of the fandom of the work "f1" of "originalsite"
    And the site "originalsite" gives the work "o2" as an original
    And the user says the work "o2" of "originalsite" is of that universe
    And the background has run
    Then the characters "fake:C1, fake:C2" of that universe are to choose for the work "o2" of "originalsite", here and there
