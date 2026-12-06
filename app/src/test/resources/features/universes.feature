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
    Then the universe of the fandom "anime/vampire-holmes" of "penneda" is of the fandom "named-Vampire Holmes" of "penneda" too
    When the background has run
    Then the universe of the fandom "anime/vampire-holmes" of "penneda" is of that fandom alone

  Scenario: The user lets go of a fandom no work has, of a name of its own; one works have, or the last, is kept
    Given the extension sends the works of "penneda":
      | work | fandoms           |
      | lg1  | lg-old:Working!!! |
      | lg1  | lg-new:Wagnaria!! |
    Then letting go of the fandom "lg-old" of "penneda" is refused: "fandomLast"
    When the user merges the universe of the fandom "lg-old" of "penneda" into the universe of the fandom "lg-new" of "penneda"
    Then letting go of the fandom "lg-new" of "penneda" is refused: "fandomHasWorks"
    When the user lets go of the fandom "lg-old" of "penneda"
    Then the universe of the fandom "lg-new" of "penneda" is of that fandom alone

  Scenario: The user's answers on a universe merged go with it into the one it is merged into, "not clear" too
    Given the extension sends the works of "penneda":
      | work | fandoms            |
      | mg1  | mgaway:Merged away |
    And the extension sends the works of "pennedb":
      | work | fandoms            |
      | mg2  | mginto:Merged into |
    And the user says the work "mg1" of "penneda" is of the universe of the fandom "mgaway" of "penneda"
    And the user says it is not clear whether the work "mg2" of "pennedb" is of the universe of the fandom "mgaway" of "penneda"
    When the user merges the universe of the fandom "mgaway" of "penneda" into the universe of the fandom "mginto" of "pennedb"
    Then the work "mg1" of "penneda" is said of the universe of the fandom "mginto" of "pennedb", the work "mg2" of "pennedb" not clear of it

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
    When the user tells the universe of the fandom "starfleet" of "penneda" apart from the universe of the fandom "cadets" of "penneda"
    # Merged, the universe told apart is told apart from the one it was merged into
    And the user merges the universe of the fandom "starfleet" of "penneda" into the universe of the fandom "academy" of "pennedb"
    Then the universe of the fandom "academy" of "pennedb" is of the fandom "starfleet" of "penneda" too
    When the background has run
    Then the universes alike the universe of the fandom "academy" of "pennedb" list the universe of the fandom "cadets" of "penneda", said different
    And the page of the models shows the likeness of the fandoms' names learnt
    When the user compares the ways a site's fandom is read
    Then every way found the universes the user made
    When the user chooses the way "NAMES" a site's fandom is read
    Then the universes alike the universe of the fandom "academy" of "pennedb" list the universe of the fandom "cadets" of "penneda", said different
    When the user chooses the way "ADDED" a site's fandom is read
    Then the universes alike the universe of the fandom "academy" of "pennedb" list the universe of the fandom "cadets" of "penneda", said different
    When the user chooses the way "SYNONYMS" a site's fandom is read
    Then the universes alike the universe of the fandom "academy" of "pennedb" list the universe of the fandom "cadets" of "penneda", said different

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
    Then the universe of the fandom "nautilus" of "penneda" counts 1 work of it

  Scenario: A character of the universe a work is said of is offered by "…" with its page in the catalogue
    Given the user adds the universe "U3" of "fake"
    And the extension sends the works of "pennedb":
      | work |
      | dv1  |
    When the user answers on the works of "pennedb":
      | work | field    | value    | answer |
      | dv1  | universe | Deep sea | yes    |
    Then the more "characters" of the work "dv1" of "pennedb" offer "Diver", with its page "https://fake.example/C3"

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
    Then taking the universe "U3" of "fake" off its entry is refused unconfirmed, told to take 1 character, 2 answers of 1 work, 3 characters staying
    When the user takes the universe "U3" of "fake" off its entry, confirmed
    Then the entry "U3" of "fake" is gone with its characters, the work "rm1" of "pennedb" answered on "C3" no more
