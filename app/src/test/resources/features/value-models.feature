@ci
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
    And the user adds the universe "U4" of "fake"
    And the site "ownsite" has the works:
      | work | annotation                              | pairings | fandoms                         |
      | lone | Words of saga of figures and its people | Figure 3 | saga of figures:Saga of figures |
    And the user answers on the works "lone" of "ownsite":
      | field    | value      | answer |
      | universe | U4 of fake | yes    |
    And the background has run
    Then the work "lone" of "ownsite" is offered its characters:
      | Figure 3 | above Aria Vell |
    And the user chooses back the way the field "characters" of "ownsite" of "books" read the cast

  @ci
  Scenario: A universe answered on its own works is not offered to the works of another fandom
    Given the site "ownsite" has 20 works of the fandom "Crown", the user saying each is of its universe alone
    And the site "ownsite" has 5 works of the fandom "Marsh", the user saying each is of its universe alone
    And the site "ownsite" has the works:
      | work  | annotation                   | pairings | fandoms   |
      | stray | Words of ward and its people | Nobody   | ward:Ward |
    Then the work "stray" of "ownsite" is offered its universe:
      | Marsh | below even odds |

  @ci
  Scenario: Fitted again and again on the same answers, the characters are offered as they were
    Given the user chooses the way "cast-every" the field "characters" of "ownsite" of "books" reads the cast
    And the site "ownsite" has 30 works of the saga of figures, each line naming "Bram Holt" and one of 10 more of its people, the user adding what every line names, all named
    And the user adds the universe "U4" of "fake"
    And the site "ownsite" has the works:
      | work | annotation                              | pairings | fandoms                         |
      | kept | Words of saga of figures and its people | Figure 5 | saga of figures:Saga of figures |
    And the user answers on the works "kept" of "ownsite":
      | field    | value      | answer |
      | universe | U4 of fake | yes    |
    And the background has run
    # The user's "no" of "all named" on Figure 9 of bram1 is taken back as a "yes" on it is: the answers are the same
    # from here on
    And the user answers on the works of "ownsite":
      | work  | field      | value    | answer |
      | bram1 | characters | Figure 9 | yes    |
    And the background has run
    And the user answers on the works of "ownsite":
      | work  | field      | value    | answer     |
      | bram1 | characters | Figure 9 | taken back |
    And the background has run
    And the work "kept" of "ownsite" is offered its characters:
      | every one | noted |
    # The characters' model fitted again on the same answers, twice over
    When the user answers on the works of "ownsite":
      | work  | field      | value    | answer |
      | bram1 | characters | Figure 9 | yes    |
    And the background has run
    And the user answers on the works of "ownsite":
      | work  | field      | value    | answer     |
      | bram1 | characters | Figure 9 | taken back |
    And the background has run
    And the user answers on the works of "ownsite":
      | work  | field      | value    | answer |
      | bram1 | characters | Figure 9 | yes    |
    And the background has run
    And the user answers on the works of "ownsite":
      | work  | field      | value    | answer     |
      | bram1 | characters | Figure 9 | taken back |
    And the background has run
    Then the work "kept" of "ownsite" is offered its characters:
      | every one | as noted |
    And the user chooses back the way the field "characters" of "ownsite" of "books" read the cast

  Scenario: An answer on a character fits the characters' model again, the universe's current by its dates and not read
    Given the site "ownsite" has 20 works of the fandom "Ford", the user saying each is of its universe alone
    And the models of "books" are:
      | model                 | fitted at |
      | universe of ownsite   | noted     |
      | characters of ownsite | noted     |
    When the user answers on the works of "ownsite":
      | work  | field      | value    | answer |
      | ford1 | characters | Figure 4 | yes    |
    And the background has run
    Then the models of "books" are:
      | model                 | fitted at        |
      | universe of ownsite   | as noted         |
      | characters of ownsite | later than noted |

  @ci
  Scenario: The works answered on a character merged into another are learnt as that one's, and as its own once parted
    Given the user chooses the way "cast-every" the field "characters" of "ownsite" of "books" reads the cast
    And the site "ownsite" has 30 works of the saga of figures, each line naming "Aria Vell" and one of 10 more of its people, the user adding what every line names, all named
    And the user adds the universe "U4" of "fake"
    # Figure 3 made one with Figure 7: the works answered on Figure 3 learnt as Figure 7's, the line naming it read so
    When the user merges the character "fake:F4" into "fake:F8"
    And the site "ownsite" has the works:
      | work  | annotation                              | pairings | fandoms                         |
      | twins | Words of saga of figures and its people | Figure 3 | saga of figures:Saga of figures |
    And the user answers on the works "twins" of "ownsite":
      | field    | value      | answer |
      | universe | U4 of fake | yes    |
    And the background has run
    Then the work "twins" of "ownsite" is offered its characters:
      | Figure 7 | some |
      | Figure 3 | none |
    When the user parts the character "fake:F4" from the one it is merged into
    And the background has run
    Then the work "twins" of "ownsite" is offered its characters:
      | Figure 3 | some |
    And the user chooses back the way the field "characters" of "ownsite" of "books" read the cast
