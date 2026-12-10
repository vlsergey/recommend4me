Feature: The values of a facet found by a piece of their names
  As the user picks a value to add to a work, and as the user looks for one in a filter of the list, the values are
  found by a piece of their names as the user reads them: a language and a kind of a work by their names in the
  language the model reads them in (Russian), a pairing by a piece of the name of either of its characters — of the
  pairings the works of the type have. Of the content type of two sites ("penned").

  Scenario: A language, a kind and a pairing are found by a piece of their names
    Given the user adds the universe "U1" of "fake"
    And the background has run
    And the extension sends the works of "penneda":
      | work |
      | fv1  |
    When the user answers on the works of "penneda":
      | work | field    | value                 | answer |
      | fv1  | pairings | pair:fake:C1\|fake:C2 | yes    |
    And the background has run
    Then the values of the "languages" of "penneda" found by "англ" to add to a work include "en"
    And the values of the "kind" of "penneda" found by "фанф" to add to a work include "fanfiction"
    And the values of the "pairings" of "penneda" found by "pilo" to add to a work include "pair:fake:C1|fake:C2"
    And the filter of the "pairings" of "penned" found by "capt" lists "pair:fake:C1|fake:C2"
    And the screen of the pairings lists "pair:fake:C1|fake:C2" named "Pilot / Captain", the user saying a work has it

  Scenario: A value the user made up by its name is found by a piece of it
    Given the extension sends the works of "penneda":
      | work |
      | fv9  |
    When the user answers on the works of "penneda":
      | work | field     | value   | answer |
      | fv9  | languages | Klingon | yes    |
    Then the values of the "languages" of "penneda" found by "kling" to add to a work include "klingon"
