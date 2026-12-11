@ci
Feature: The likeness of the fandoms' names, learnt again when it is due
  The likeness of the fandoms' names is learnt again at once of the user's word on the universes; of what changed by no
  word of the user's — the names of the sites' fandoms encoded, what a site tells of its fandoms — it is counted beside
  the likeness, and learnt again once they come to a hundredth of the universes it was learnt of, the count let go
  then. On the page of the models: learnt when the user asks, the ways a site's fandom is read compared when asked, and
  the way the universes alike one are found by chosen, an unknown one refused. Of the sites "penneda" and "pennedb",
  the fandoms of each scenario its own.

  Scenario: What changed by no word of the user's is counted, and learnt once it is a hundredth of the universes
    # Two fandoms of two sites merged and one told apart: the user's word the likeness learns of
    Given the extension sends the works of "penneda":
      | work | fandoms                          |
      | lk1  | lk-harbour:Harbour Chronicles    |
      | lk2  | lk-docks:Docks of the Harbour    |
    And the extension sends the works of "pennedb":
      | work | fandoms                                 |
      | lk3  | lk-chronicles:Chronicles of the Harbour |
    When the user relates the universes:
      | universe                     | relation    | other                           |
      | fandom lk-harbour of penneda | apart from  | fandom lk-docks of penneda      |
      | fandom lk-harbour of penneda | merged into | fandom lk-chronicles of pennedb |
    And the user has the likeness of the fandoms' names learnt
    Then the page of the models shows the likeness of the fandoms' names:
      | fact            | value |
      | learnt          | yes   |
      | changes counted | 0     |
    When the site "penneda" tells of its fandoms one under another, once short of the likeness learnt again
    Then the page of the models shows the likeness of the fandoms' names:
      | fact            | value           |
      | to be learnt    | no              |
      | changes counted | as many as told |
    When the site "penneda" tells of its fandoms one under another once more
    Then the page of the models shows the likeness of the fandoms' names:
      | fact         | value |
      | to be learnt | yes   |
    When the background has run
    Then the page of the models shows the likeness of the fandoms' names:
      | fact            | value |
      | to be learnt    | no    |
      | changes counted | 0     |

  Scenario: The user's word on the universes is learnt at once
    Given the extension sends the works of "penneda":
      | work | fandoms                |
      | lk4  | lk-bay:Bay Chronicles  |
    And the extension sends the works of "pennedb":
      | work | fandoms                               |
      | lk5  | lk-bay-tales:Chronicles of the Bay    |
    And the user has the likeness of the fandoms' names learnt
    Then the page of the models shows the likeness of the fandoms' names:
      | fact         | value |
      | to be learnt | no    |
    When the user relates the universes:
      | universe                 | relation | other                          |
      | fandom lk-bay of penneda | under    | fandom lk-bay-tales of pennedb |
    Then the page of the models shows the likeness of the fandoms' names:
      | fact         | value |
      | to be learnt | yes   |
    And the background has run

  Scenario: The page of the models shows the likeness, learns it and compares the ways when asked, a way chosen kept
    Given the extension sends the works of "penneda":
      | work | fandoms                |
      | lk6  | lk-port:Port Tales     |
    And the extension sends the works of "pennedb":
      | work | fandoms                        |
      | lk7  | lk-port-tales:Tales of a Port  |
    And the user relates the universes:
      | universe                  | relation    | other                           |
      | fandom lk-port of penneda | merged into | fandom lk-port-tales of pennedb |
    # The synonyms, of none chosen
    Then the page of the models shows the likeness of the fandoms' names:
      | fact | value    |
      | way  | SYNONYMS |
    When the user has the likeness of the fandoms' names learnt
    And the user compares the ways a site's fandom is read
    Then the page of the models shows the likeness of the fandoms' names:
      | fact          | value     |
      | ways compared | every way |
    And choosing the way "NONE" a site's fandom is read is refused
    When the user chooses the way "NAMES" a site's fandom is read
    Then the page of the models shows the likeness of the fandoms' names:
      | fact | value |
      | way  | NAMES |
