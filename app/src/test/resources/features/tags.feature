Feature: The user's word on a work's tags as the tags stand one under another
  A tag under another is a kind of it: the work that has it has the one above. So the user's words on the two of one
  work never say both that it has the tag under and has not the tag above.

  Scenario: A tag under one the user said the work has not is not confirmed, the tag above named
    Given the site "penneda" has the works:
      | work | title          | tags                  |
      | tu1  | Harbour lights | tu-sea,tu-lighthouses |
    And the user puts the tag "tu-lighthouses" of "penneda" under its tag "tu-sea"
    When the user answers on the works of "penneda":
      | work | field | value  | answer |
      | tu1  | tags  | tu-sea | no     |
    Then confirming the tag "tu-lighthouses" of the work "tu1" of "penneda" is refused, said not to have the tag "tu-sea"

  Scenario: A tag shown by a tag under it the site gives takes the user's own word, the user's "has not" taking that one too
    Given the site "penneda" has the works:
      | work | title       | tags     |
      | tu2  | Quay songs  | tu-quays |
      | tu3  | Shore winds | tu-shore |
    And the user puts the tag "tu-quays" of "penneda" under its tag "tu-shore"
    Then the work "tu2" of "penneda" has its tag "tu-shore" by a tag under it, answered on by itself
    When the user answers on the works of "penneda":
      | work | field | value    | answer |
      | tu2  | tags  | tu-shore | no     |
    Then the work "tu2" of "penneda" shows none of its tags:
      | tu-quays |

  Scenario: A tag shown by a tag under it the user said the work has is not answered on by itself
    Given the site "penneda" has the works:
      | work | title       | tags         |
      | tu4  | Pier lamps  | tu-piers     |
      | tu5  | Coast roads | tu-coastline |
    And the user puts the tag "tu-piers" of "penneda" under its tag "tu-coastline"
    When the user answers on the works of "penneda":
      | work | field | value    | answer |
      | tu4  | tags  | tu-piers | yes    |
    Then the work "tu4" of "penneda" has its tag "tu-coastline" by a tag under it, not answered on by itself
