@ci
Feature: The universes of the sites' fandoms, alike by their names
  Every site's fandom is a universe of its own at first; the user merges two universes into one and tells two apart.
  The names of the sites' fandoms are encoded in the background, and the universes alike one are told by them, through
  the likeness of the names the user's word on the universes taught — learnt in the background too, and shown on the
  page of the models, where the ways a site's fandom is read are compared and one chosen. An entry of a catalogue a
  universe is taken off, bound to no other, goes from the dictionary with its characters and the user's answers on them
  only as the user confirms it, told first what goes. A site's fandom no work has any more goes as the twin of the
  fandom of its name the works have, one the site gave by its name alone too; one of a name of its own the user lets go
  of, the universe staying of the others — never one works have, nor the last of its universe. Of the content type of
  two sites ("penned").

  Scenario: A fandom the site gave by its name alone, no work's now, goes as the twin of the fandom of its name works have
    Given the extension sends the works of "penneda":
      | work | fandoms                             |
      | vh1  | named-Vampire Holmes:Vampire Holmes |
      | vh1  | anime/vampire-holmes:Vampire Holmes |
    Then the universe "fandom anime/vampire-holmes of penneda" shows:
      | fact    | value                                                              |
      | fandoms | anime/vampire-holmes of penneda, named-Vampire Holmes of penneda |
    When the background has run
    Then the universe "fandom anime/vampire-holmes of penneda" shows:
      | fact    | value                           |
      | fandoms | anime/vampire-holmes of penneda |

  Scenario: The user lets go of a fandom no work has, of a name of its own; one works have, or the last, is kept
    Given the extension sends the works of "penneda":
      | work | fandoms           |
      | lg1  | lg-old:Working!!! |
      | lg1  | lg-new:Wagnaria!! |
    When the user moves the fandoms of "penneda":
      | fandom | to      | refused    |
      | lg-old | nowhere | fandomLast |
    And the user relates the universes:
      | universe                 | relation    | other                    |
      | fandom lg-old of penneda | merged into | fandom lg-new of penneda |
    And the user moves the fandoms of "penneda":
      | fandom | to      | refused        |
      | lg-new | nowhere | fandomHasWorks |
      | lg-old | nowhere |                |
    Then the universe "fandom lg-new of penneda" shows:
      | fact    | value             |
      | fandoms | lg-new of penneda |

  Scenario: The user's answers on a universe merged go with it into the one it is merged into, "not clear" too
    Given the extension sends the works of "penneda":
      | work | fandoms            |
      | mg1  | mgaway:Merged away |
    And the extension sends the works of "pennedb":
      | work | fandoms            |
      | mg2  | mginto:Merged into |
    And the user answers on the works "mg1" of "penneda":
      | field    | value                    | answer |
      | universe | fandom mgaway of penneda | yes    |
    And the user answers on the works "mg2" of "pennedb":
      | field    | value                    | answer  |
      | universe | fandom mgaway of penneda | unclear |
    When the user relates the universes:
      | universe                 | relation    | other                    |
      | fandom mgaway of penneda | merged into | fandom mginto of pennedb |
    Then the work "mg1" of "penneda" has of its universe:
      | what     | values                   |
      | answered | fandom mginto of pennedb |
    And the work "mg2" of "pennedb" has of its universe:
      | what              | values                   |
      | answered not clear | fandom mginto of pennedb |

  Scenario: Two fandoms merged teach the likeness of the names, and a universe told apart is alike, said different
    Given the extension sends the works of "penneda":
      | work | fandoms                     |
      | fl1  | starfleet:Starfleet Academy |
    And the extension sends the works of "pennedb":
      | work | fandoms                          |
      | fl2  | academy:Academy of the Starfleet |
    And the extension sends the works of "penneda":
      | work | fandoms                 |
      | fl3  | cadets:Starfleet cadets |
    # A site's catalogue of its fandoms says what each is of: a description beside a name
    And the extension sends the page "https://ficbook.net/fanfiction/musicals?p=19" saved as "source-ficbook/pages/fandoms-catalogue.html"
    # Merged, the universe told apart is told apart from the one it was merged into
    When the user relates the universes:
      | universe                    | relation    | other                       |
      | fandom starfleet of penneda | apart from  | fandom cadets of penneda    |
      | fandom starfleet of penneda | merged into | fandom academy of pennedb   |
    Then the universe "fandom academy of pennedb" shows:
      | fact    | value                                           |
      | fandoms | academy of pennedb, starfleet of penneda        |
    When the background has run
    Then among the universes alike "fandom academy of pennedb":
      | universe                 | relation  |
      | fandom cadets of penneda | different |
    And the page of the models shows the likeness of the fandoms' names:
      | fact   | value |
      | learnt | yes   |
    When the user compares the ways a site's fandom is read
    Then the page of the models shows the likeness of the fandoms' names:
      | fact                                        | value     |
      | ways compared                               | every way |
      | every way found the universes the user made | yes       |
    When the user chooses the way "NAMES" a site's fandom is read
    Then among the universes alike "fandom academy of pennedb":
      | universe                 | relation  |
      | fandom cadets of penneda | different |
    When the user chooses the way "ADDED" a site's fandom is read
    Then among the universes alike "fandom academy of pennedb":
      | universe                 | relation  |
      | fandom cadets of penneda | different |
    When the user chooses the way "SYNONYMS" a site's fandom is read
    Then among the universes alike "fandom academy of pennedb":
      | universe                 | relation  |
      | fandom cadets of penneda | different |

  Scenario: A site's fandom the catalogue states the site's tag of a universe drafts its works that universe
    Given the user adds the universe "U1" of "fake"
    When the extension sends the works of "penneda":
      | work | fandoms               |
      | fl5  | saga:Space Opera Saga |
    Then the work "fl5" of "penneda" shows among its universe:
      | Space opera |

  Scenario: Before the model of the texts is in its folder, a site's fandom drafts its works' universe all the same
    Given the user adds the universe "U1" of "fake"
    And the model of the texts is not in the folder of the models
    When the extension sends the works of "penneda":
      | work | fandoms               |
      | fl6  | saga:Space Opera Saga |
    Then the work "fl6" of "penneda" shows among its universe:
      | Space opera |
    And the page of the model of "penned" tells the model of the texts is not found

  Scenario: A fandom bound and not counted yet when the application stopped is counted as it starts again
    Given the extension sends the works of "penneda":
      | work | fandoms                |
      | fl4  | nautilus:Nautilus crew |
    When the application starts again
    And the background has run
    Then the universe "fandom nautilus of penneda" shows:
      | fact                        | value |
      | works of the fandom nautilus | 1    |

  Scenario: A character of the universe a work is said of is offered by "…" with its page in the catalogue
    Given the user adds the universe "U3" of "fake"
    And the extension sends the works of "pennedb":
      | work |
      | dv1  |
    When the user answers on the works of "pennedb":
      | work | field    | value    | answer |
      | dv1  | universe | Deep sea | yes    |
    Then the work "dv1" of "pennedb" offers more of its characters:
      | value   | offered | name  | page                      |
      | fake:C3 | yes     | Diver | https://fake.example/C3   |

  Scenario: An entry taken off its last universe goes only as the user confirmed it, told first what goes with it
    # The deep sea's diver is its own; its pilot, captain and station are the space opera's too
    Given the user adds the universe "U1" of "fake"
    And the user adds the universe "U3" of "fake"
    And the extension sends the works of "pennedb":
      | work |
      | rm1  |
    And the user answers on the works of "pennedb":
      | work | field      | value                 | answer  |
      | rm1  | characters | fake:C3               | yes     |
      | rm1  | pairings   | pair:fake:C1\|fake:C3 | unclear |
    Then the work "rm1" of "pennedb" has of its pairings:
      | what               | values                |
      | answered not clear | pair:fake:C1\|fake:C3 |
    And taking the universe "U3 of fake" off its entry asks first:
      | fact               | value |
      | characters going   | 1     |
      | answers going      | 2     |
      | works answered on  | 1     |
      | characters staying | 3     |
    When the user takes the universe "U3 of fake" off its entry, confirmed
    Then the entry "U3" of "fake" shows its characters:
      | character |
    And the work "rm1" of "pennedb" has of its characters:
      | what     | values |
      | answered | none   |
    # The diver a character no more: the answers on it and on its pairing with the pilot gone
    And the work "rm1" of "pennedb" has of its pairings:
      | what                       | values |
      | answered                   | none   |
      | answered, the work has not | none   |
