@ci
Feature: The authors bound to the entries of the catalogues
  An author is bound by the user to an entry of a catalogue — a person of Wikidata —, found by its name; the entries
  found tell the authors bound to them. The way the chances of two authors being one person are told is a plugin the user
  chooses. Of the content type of two sites ("penned"), its catalogue the tests' own ("fake").

  Scenario: An author bound to an entry found by its name is told with it, and unbound is not
    Given the site "penneda" has the works:
      | work | title         | authors        |
      | ae1  | Keel and sail | ae-lee:Ann Lee |
    Then the entries named "vessel" found for the authors of "penned" show:
      | entry      | authors |
      | E2 of fake | none    |
    When the user binds the author "ae-lee" of "penneda" to the entry "E2" of "fake"
    Then the entries named "vessel" found for the authors of "penned" show:
      | entry      | authors           |
      | E2 of fake | ae-lee of penneda |
    When the user unbinds the author "ae-lee" of "penneda" from the entry "E2" of "fake"
    Then the entries named "vessel" found for the authors of "penned" show:
      | entry      | authors |
      | E2 of fake | none    |

  Scenario: The plugin of the chances of two authors is chosen, one of no plugin refused, and chosen back
    When the user chooses the plugin "pairwise-logistic" for the pairs of authors of "penned"
    Then choosing the plugin "no-such-plugin" for the pairs of authors of "penned" is refused
    And the user chooses back the plugin the pairs of authors of "penned" had
