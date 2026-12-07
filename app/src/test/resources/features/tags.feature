@ci
Feature: The user's word on a work's tags as the tags stand one under another
  A tag under another is a kind of it: the work that has it has the one above. So the user's words on the two of one
  work never say both that it has the tag under and has not the tag above.

  Scenario: A tag under one the user said the work has not is not confirmed, the tag above named
    Given the site "penneda" has the works:
      | work | title          | tags                  |
      | tu1  | Harbour lights | tu-sea,tu-lighthouses |
    And the user says on the screens of the tags of "penneda":
      | tag    | says     | what           |
      | tu-sea | is above | tu-lighthouses |
    When the user answers on the works of "penneda":
      | work | field | value  | answer |
      | tu1  | tags  | tu-sea | no     |
    # By the field and by the marking alike
    Then the user's answers on the tags of the works of "penneda" are refused:
      | work | tag            | answer | refused          | naming |
      | tu1  | tu-lighthouses | yes    | tagUnderRejected | tu-sea |

  Scenario: A tag shown by a tag under it the site gives takes the user's own word, the user's "has not" taking that one too
    Given the site "penneda" has the works:
      | work | title       | tags     |
      | tu2  | Quay songs  | tu-quays |
      | tu3  | Shore winds | tu-shore |
    And the user says on the screens of the tags of "penneda":
      | tag      | says     | what     |
      | tu-shore | is above | tu-quays |
    Then the work "tu2" of "penneda" shows among its tags:
      | Tu-shore | ↑    |
      | Tu-quays | site |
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
    And the user says on the screens of the tags of "penneda":
      | tag          | says     | what     |
      | tu-coastline | is above | tu-piers |
    When the user answers on the works of "penneda":
      | work | field | value    | answer |
      | tu4  | tags  | tu-piers | yes    |
    Then the work "tu4" of "penneda" shows among its tags:
      | Tu-coastline | ↑ by an answer  |
      | Tu-piers     | confirmed, site |
    And the user's words on the tags of the work "tu4" of "penneda" are:
      | tu-piers | yes |
