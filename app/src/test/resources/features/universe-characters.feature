@ci
Feature: The characters, the pairings and the universe of a work worked out within its universes
  The works of a universe — pilots, named by their site's line of pairings — and works of none — knights —, of most of
  them the user's word: what characters and what pairing, and no other. The model of the characters and the pairings,
  fitted after the quiet (here at once), gives a work of the universe its characters and its pairing, offers the rest
  it may have by how often its texts name them, a character a work's main one or its secondary one, never both; the
  universe of a fan fiction worked out as its characters are. Learnt by the bilinear suggester, as the application's
  own, of a site of its own ("universesite"): its models of its own works.

  Background:
    Given the fields of the site "universesite" are learnt by "bilinear-2"
    And the user adds the universe "U2" of "fake"
    And the site "universesite" has 12 works of each of:
      | work | title     | tags    | annotation                                   | pairings        |
      | p#   | Pilots #  | space   | Pilots fly starships in orbit near planets # | Pilot/Captain   |
      | q#   | Knights # | dragons | A knight guards the princess in the castle # | Knight/Princess |
    And the user answers on the works "p1..p12" of "universesite":
      | field    | value      | answer |
      | universe | U2 of fake | yes    |
    And the user answers on the works "p1..p9" of "universesite":
      | field      | value                 | answer    |
      | characters | fake:C1               | yes       |
      | characters | fake:C2               | yes       |
      | characters |                       | all named |
      | pairings   | pair:fake:C1\|fake:C2 | yes       |
      | pairings   |                       | all named |
    And the user answers on the works "q1..q6" of "universesite":
      | field      | value | answer    |
      | universe   |       | all named |
      | characters |       | all named |
    # Two items of the site the user said are one work: held out of what is learnt together
    And the user says the work "p4" of "universesite" and the work "p5" of "universesite" of "books" are one work
    # The models fitted after the quiet, the pairings made of the characters the model gave
    And the background has run

  Scenario: A work of the universe is given its characters and its pairing; a work said of no universe none of one
    # Beside the two it gives, no other character is guessed: no work was named with another (owner, 2026-12-01)
    Then the work "p10" of "universesite" shows its characters:
      | Pilot   |
      | Captain |
    And the work "p10" of "universesite" has of its characters:
      | what                 | values                    |
      | given by the model   | Pilot, Captain            |
      | site says            | Pilot/Captain             |
      | offered of no chance | ОЖП (оригинальный женский персонаж) |
    # Kept for the filters in the index of the list, filled after the models: the filter of the list runs no model
    When the background has run
    Then the list of the works of "universesite", a value of a field shown alone, lists:
      | field      | value   | work | listed |
      | characters | fake:C1 | p10  | yes    |
      | characters | fake:C2 | p10  | yes    |
    And the work "p10" of "universesite" has of its pairings:
      | what  | values          |
      | given | Pilot / Captain |
    # A universe the model gives a work lets it have the universe's characters, confirmed or not
    And the work "q11" of "universesite" has of its characters:
      | what                                                     | values             |
      | given or offered, if the model gives it the universe U2 of fake | a character of fake |
    # Said to have no universe, a work has no characters of one: only its site's line, and the original characters
    # offered
    When the user answers on the works of "universesite":
      | work | field    | value | answer    |
      | q11  | universe |       | all named |
    Then the work "q11" of "universesite" has of its characters:
      | what      | values          |
      | given     | none            |
      | site says | Knight/Princess |
    And the work "q11" of "universesite" has of its pairings:
      | what      | values          |
      | given     | none            |
      | site says | Knight/Princess |
    # While the model still gives Captain a main role, a secondary answer has to show in that role.
    When the user answers on the works of "universesite":
      | work | field                | value   | answer |
      | p10  | secondary-characters | fake:C2 | yes    |
    Then the work "p10" of "universesite" has of its characters:
      | what                      | values  |
      | neither shown nor offered | fake:C2 |
    And the work "p10" of "universesite" has of its secondary-characters:
      | what  | values  |
      | shown | fake:C2 |

  Scenario: The user's own name of a character and of a universe over the catalogue's, shown everywhere in its place
    When the user names the entry "C1" of "fake" "Лётчица"
    Then the work "p11" of "universesite" shows among its characters:
      | Лётчица |
    # Kept as the universe is read again from the catalogue, its characters made anew
    When the user adds the universe "U2" of "fake"
    Then the work "p11" of "universesite" shows among its characters:
      | Лётчица |
    And the entry "U2" of "fake" shows among its characters:
      | character | names                     |
      | C1        | Лётчица, Pilot, The Pilot |
    When the user names the entry "U2" of "fake" "Флот"
    Then the universe "U2 of fake" shows:
      | fact                  | value |
      | name in the list      | Флот  |
      | entry name            | Fleet |
      | entry named by the user | Флот |
    # Taken back: the catalogue's names again
    When the user names the entry "C1" of "fake" ""
    And the user names the entry "U2" of "fake" ""
    Then the work "p11" of "universesite" shows among its characters:
      | Pilot |
    And the universe "U2 of fake" shows:
      | fact                    | value |
      | entry named by the user | none  |

  Scenario: A new work of the universe is offered its characters by how its texts name them; main or secondary, never both
    # A name of one word is a name written with a capital: the lower-case "captain" names nobody
    Given the extension sends the works of "universesite":
      | work | title       | tags  | annotation                                                                                     |
      | nc1  | The captain | space | The Captain commands. The Captain waits. The Captain sleeps, the captain of the guard does not |
    And the user answers on the works "nc1" of "universesite":
      | field    | value      | answer |
      | universe | U2 of fake | yes    |
    And the background has run
    And the background has run
    # How often its texts name every character is counted for its candidates alone; the candidates wait for nothing,
    # a value the card gives never offered beside it
    When the background has run
    # The likeliest first; after them those the model has no chance of — the original characters, no work was named
    # with them — the most named first
    Then the work "nc1" of "universesite" has of its characters:
      | what                       | values                                                                      |
      | given or offered, not both | fake:C1, fake:C2, oc:female, oc:male                                        |
      | offered in order           | the likeliest first, then those of no chance                                |
    And the work "nc1" of "universesite" offers more of its characters:
      | value   | offered   | name    | times named |
      | fake:C2 | if at all | Captain | 3           |
      | oc:male | if at all |         | 0           |
    # "…": the likeliest so many, then so many more of the rest the texts name three times at least, the most named
    # first, each once
    And "…" of the characters of the work "nc1" of "universesite" offers the likeliest 1, then the 2 most named 3 times at least
    And the passages of the work "nc1" of "universesite" naming its characters "fake:C2" are of its annotation
    And the more values of the field "nope" of the work "nc1" of "universesite" are refused: no such field
    # The passages naming a pairing: those naming both its characters together, of a work the user said has both
    Given the extension sends the works of "universesite":
      | work | title   | tags  | annotation                                                       |
      | nc2  | Wingmen | space | The Pilot and the Captain fly together. The Captain lands alone. |
    And the user answers on the works "nc2" of "universesite":
      | field      | value      | answer |
      | universe   | U2 of fake | yes    |
      | characters | fake:C1    | yes    |
      | characters | fake:C2    | yes    |
    And the background has run
    When the background has run
    And the background has run
    Then the passages of the work "nc2" of "universesite" naming its pairings "pair:fake:C1|fake:C2" are of its annotation
    # No work has a secondary character yet: nothing learnt, every character of the universe offered all the same, with
    # every name it goes by — unless given as a main one
    And the work "nc1" of "universesite" has of its secondary-characters:
      | what                                         | values                    |
      | offered, every one of no chance              | some                      |
      | offered by its names, unless a main one      | fake:C1: Pilot, The Pilot |
    When the user answers on the works of "universesite":
      | work | field      | value   | answer |
      | nc1  | characters | fake:C1 | yes    |
    And the background has run
    Then the work "nc1" of "universesite" has of its secondary-characters:
      | what                                  | values  |
      | neither shown nor offered             | fake:C1 |
      | shown or offered, else shown of the characters | fake:C2 |
    # Said secondary, it leaves the main ones — the model's word yields to the user's; the answer tells the page of both
    When the user answers on the works of "universesite":
      | work | field                | value   | answer |
      | nc1  | secondary-characters | fake:C2 | yes    |
    Then the work "nc1" of "universesite" has of its characters:
      | what                      | values  |
      | neither shown nor offered | fake:C2 |
    And the answer tells of the fields:
      | field                | hides   | answered on | not answered on |
      | secondary-characters |         | fake:C2     |                 |
      | characters           | fake:C2 |             |                 |
    # Said main then, it is secondary no more: the earlier answer is taken back, not shown crossed out
    When the user answers on the works of "universesite":
      | work | field      | value   | answer |
      | nc1  | characters | fake:C2 | yes    |
    Then the work "nc1" of "universesite" has of its characters:
      | what  | values  |
      | shown | fake:C2 |
    And the work "nc1" of "universesite" has of its secondary-characters:
      | what      | values  |
      | not shown | fake:C2 |
    And the answer tells of the fields:
      | field                | hides   | answered on | not answered on |
      | secondary-characters | fake:C2 |             | fake:C2         |
      | characters           |         | fake:C2     |                 |
    # The original characters are many persons: in both
    When the user answers on the works of "universesite":
      | work | field      | value     | answer |
      | nc1  | characters | oc:female | yes    |
    And the background has run
    Then the work "nc1" of "universesite" has of its secondary-characters:
      | what             | values    |
      | shown or offered | oc:female |
    # Shown by the key of its words; its name, which the model reads, stays one language. Every pair of the work's main
    # characters is given or offered, a pair of characters added after the fitting too
    And the work "nc1" of "universesite" has of its characters:
      | what                 | values                                         |
      | name of oc:female    | ОЖП (оригинальный женский персонаж)            |
      | name key of oc:female | standard:character.oc-female                  |
    And the work "nc1" of "universesite" has of its pairings:
      | what                                                    | values                 |
      | shown or offered, every pair of the main and the original characters | pair:fake:C2\|oc:female |

  Scenario: The universe of a fan fiction worked out as its characters are; all named, no other offered till taken back
    Given the extension sends the works of "universesite":
      | work | title       | tags  | annotation         |
      | f1   | Fleet tales | space | Ships of the fleet |
    And the user answers on the works of "universesite":
      | work | field | value      | answer |
      | f1   | kind  | fanfiction | yes    |
    And the background has run
    # Given when likely — beside U1, whose fandom "space" is f1's too —, else offered first
    Then the work "f1" of "universesite" has of its universe:
      | what                   | values |
      | shown or offered first | U2 of fake |
    # A universe a work was named with is among the values a work is scored by once the facet is fitted again
    When the user adds the universe "U1" of "fake"
    And the user adds the universe "U3" of "fake"
    And the extension sends the works of "universesite":
      | work | title             | tags  | annotation             |
      | f2   | Other fleet tales | space | Ships of another fleet |
    And the user answers on the works "f2" of "universesite":
      | field    | value      | answer |
      | universe | U1 of fake | yes    |
    And the background has run
    # A universe of the dictionary no work was named with is never guessed: given nor offered
    Then the work "f1" of "universesite" has of its universe:
      | what                      | values   |
      | neither shown nor offered | U3 of fake |
    # An answer is kept at once; the chances it changes are made as the work is read
    When the user answers on the works "f1" of "universesite":
      | field    | value      | answer |
      | universe | U2 of fake | yes    |
    Then the work "f1" of "universesite" has of its universe:
      | what             | values      |
      | shown or offered | U1 of fake |
    When the user answers on the works of "universesite":
      | work | field    | value | answer    |
      | f1   | universe |       | all named |
    Then the work "f1" of "universesite" has of its universe:
      | what                 | values |
      | all named            | yes    |
      | shown, not crossed out | U2 of fake |
      | offered              | none   |
    # The list keeps it so too, whatever the model gave it before: its filters, written in the background
    When the background has run
    Then the list of the works of "universesite", a value of a field shown alone, lists:
      | field    | value      | work | listed |
      | universe | U2 of fake | f1   | yes    |
      | universe | U1 of fake | f1   | no     |
    # Taken back, the others are offered again
    When the user answers on the works of "universesite":
      | work | field    | value | answer        |
      | f1   | universe |       | not all named |
    Then the work "f1" of "universesite" has of its universe:
      | what             | values      |
      | all named        | none        |
      | shown or offered | U1 of fake |
    And the user takes the universe "U1 of fake" off its entry, confirmed

  Scenario: An original work, an alternative history and a realistic one have no universe of another's
    Given the extension sends the works of "universesite":
      | work | title         | tags  | annotation         |
      | o1   | Our own world | space | Ships of the fleet |
    And the user answers on the works of "universesite":
      | work | field | value               | answer |
      | o1   | kind  | alternative-history | yes    |
    And the background has run
    And the extension sends the works of "universesite":
      | work | title         | tags   | annotation          |
      | o2   | A school year | school | Lessons and friends |
    And the user answers on the works of "universesite":
      | work | field | value   | answer |
      | o2   | kind  | realism | yes    |
    And the background has run
    # A standard value is shown by its key
    Then the work "o1" of "universesite" has of its kind:
      | what                        | values                                        |
      | name key of alternative-history | standard:facet.kind.value.alternative-history |
    # Counted of the index of the list, written in the queue a second after the answer
    When the background has run
    Then the list's filter of the kind of "books" lists a value of the key "standard:facet.kind.value.realism"
    Then the work "o1" of "universesite" has of its universe:
      | what    | values |
      | offered | none   |
    And the work "o2" of "universesite" has of its universe:
      | what    | values |
      | offered | none   |

  Scenario: A character the catalogue lists no more keeps the name it was shown by, answered on as it was
    Given the user adds the universe "U6" of "fake"
    And the extension sends the works of "universesite":
      | work | title    | tags  |
      | nv1  | The vale | space |
    And the user answers on the works of "universesite":
      | work | field      | value   | answer |
      | nv1  | characters | fake:M3 | yes    |
    When the user adds the universe "U6" of "fake" again, its character "M3" no more listed
    Then the work "nv1" of "universesite" shows among its characters:
      | Nora Vale |
    # Listed again: the same character, of the same name
    When the user adds the universe "U6" of "fake"
    Then the work "nv1" of "universesite" shows among its characters:
      | Nora Vale |
