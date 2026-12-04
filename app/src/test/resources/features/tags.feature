Feature: The user's word on a work's tags as the tags stand one under another
  A tag under another is a kind of it: the work that has it has the one above. So the user's words on the two of one
  work never say both that it has the tag under and has not the tag above.

  Scenario: A tag under one the user said the work has not is not confirmed, the tag above named
    Given the site "penneda" has the work "tu1" titled "Harbour lights" of the tags "tu-sea,tu-lighthouses"
    And the user puts the tag "tu-lighthouses" of "penneda" under its tag "tu-sea"
    When the user says the work "tu1" of "penneda" has not its tag "tu-sea"
    Then confirming the tag "tu-lighthouses" of the work "tu1" of "penneda" is refused, said not to have the tag "tu-sea"

  Scenario: A tag shown by a tag under it the site gives takes the user's own word, the user's "has not" taking that one too
    Given the site "penneda" has the work "tu2" titled "Quay songs" of the tags "tu-quays"
    And the site "penneda" has the work "tu3" titled "Shore winds" of the tags "tu-shore"
    And the user puts the tag "tu-quays" of "penneda" under its tag "tu-shore"
    Then the work "tu2" of "penneda" has its tag "tu-shore" by a tag under it, answered on by itself
    When the user says the work "tu2" of "penneda" has not its tag "tu-shore"
    Then the work "tu2" of "penneda" is shown without its tag "tu-quays"

  Scenario: A tag shown by a tag under it the user said the work has is not answered on by itself
    Given the site "penneda" has the work "tu4" titled "Pier lamps" of the tags "tu-piers"
    And the site "penneda" has the work "tu5" titled "Coast roads" of the tags "tu-coastline"
    And the user puts the tag "tu-piers" of "penneda" under its tag "tu-coastline"
    When the user says the work "tu4" of "penneda" has its tag "tu-piers"
    Then the work "tu4" of "penneda" has its tag "tu-coastline" by a tag under it, not answered on by itself
