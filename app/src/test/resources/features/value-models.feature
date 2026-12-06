Feature: Every value of a facet learnt of its own answers
  A value of a facet - a character, a universe, a tag - is learnt of the user's answers on it alone: what the
  model learns of one value moves no other (owner, 2026-12-04, #152: "все значения должны иметь свои независимые
  параметры"). Of ficbook it was otherwise: the penalty shared by every value, fitted again after every answer,
  climbed a step of ten each time to 1e19 for the characters and 1e38 for the universes - every work scored alike, the
  weight of the site's naming a value, shared too, at nought -, and what was left of a value was the share of yes among
  the answers on it: "Марвел" at 1.0 on every work, a character the site's line names exactly at 0.02-0.14 below the
  popular ones it does not name. Of a site of its own ("ownsite"), its characters and universes learnt by the method
  the application is installed with, the site's line read as on ficbook: by every way, the dictionary's names among
  them.

  @ci
  Scenario: A character the site's line names is offered above a popular one it does not name
    Given the user chooses the way "cast-every" the field "characters" of "ownsite" of "books" reads the cast
    And the site "ownsite" has 30 works of the saga of figures, each line naming "Aria Vell" and one of 10 more of its people, the user adding what every line names, all named
    And the site "ownsite" has a work "lone" of the saga of figures whose line names "Figure 3"
    Then the work "lone" of "ownsite" is offered the character "Figure 3" above "Aria Vell"
    And the user chooses back the way the field "characters" of "ownsite" of "books" read the cast

  @ci
  Scenario: A universe answered on its own works is not offered to the works of another fandom
    Given the site "ownsite" has 20 works of the fandom "Crown", the user saying each is of its universe alone
    And the site "ownsite" has 5 works of the fandom "Marsh", the user saying each is of its universe alone
    And the site "ownsite" has a work "stray" of the fandom "Ward" whose line names "Nobody"
    Then the work "stray" of "ownsite" is offered the universe of the fandom "Marsh" below even odds

  @ci
  Scenario: Fitted again and again on the same answers, the characters are offered as they were
    Given the user chooses the way "cast-every" the field "characters" of "ownsite" of "books" reads the cast
    And the site "ownsite" has 30 works of the saga of figures, each line naming "Bram Holt" and one of 10 more of its people, the user adding what every line names, all named
    And the site "ownsite" has a work "kept" of the saga of figures whose line names "Figure 5"
    And the chances the work "kept" of "ownsite" is offered its characters with are noted
    When the user says and takes back 3 times that the work "bram1" of "ownsite" has the character "Figure 9", the background running after each
    Then the work "kept" of "ownsite" is offered its characters with the chances noted
    And the user chooses back the way the field "characters" of "ownsite" of "books" read the cast

  @ci
  Scenario: A calibration kept in the format of another version is learnt anew as the application starts
    Given the site "ownsite" has 20 works of the fandom "Gate", the user saying each is of its universe alone
    And the calibration of the field "universe" of "ownsite" is read
    When the statement "UPDATE facet_suggester SET calibration = X'00000000' WHERE source = 'ownsite' AND facet = 'universe'" is run on "books/model"
    Then the calibration of the field "universe" of "ownsite" is not read
    When the application starts again
    Then the calibration of the field "universe" of "ownsite" is read

  Scenario: An answer on a character fits the characters' model again, the universe's current by its dates and not read
    Given the site "ownsite" has 20 works of the fandom "Ford", the user saying each is of its universe alone
    And the inputs of the field "universe" of "ownsite" are noted
    When the user answers on the works of "ownsite":
      | work  | field      | value    | answer |
      | ford1 | characters | Figure 4 | yes    |
    And the background has run
    Then the inputs of the field "universe" of "ownsite" are as noted
    And the inputs of the field "characters" of "ownsite" are later than noted
