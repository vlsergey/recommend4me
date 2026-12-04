Feature: The user's word on a work's tags as the tags stand one under another
  A tag under another is a kind of it: the work that has it has the one above. So the user's words on the two of one
  work never say both that it has the tag under and has not the tag above.

  Scenario: A tag under one the user said the work has not is not confirmed, the tag above named
    Given the site "penneda" has the work "tu1" titled "Harbour lights" of the tags "tu-sea,tu-lighthouses"
    And the user puts the tag "tu-lighthouses" of "penneda" under its tag "tu-sea"
    When the user says the work "tu1" of "penneda" has not its tag "tu-sea"
    Then confirming the tag "tu-lighthouses" of the work "tu1" of "penneda" is refused, said not to have the tag "tu-sea"
