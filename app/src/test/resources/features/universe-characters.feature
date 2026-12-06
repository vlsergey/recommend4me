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
    And the site "universesite" has 12 works of pilots said of the universe "U2" of "fake", their line of pairings "Pilot/Captain", and as many of knights, theirs "Knight/Princess"
    And of 9 pilots of "universesite" the user says the characters "fake:C1, fake:C2" and the pairing "pair:fake:C1|fake:C2", and no other of either
    And of 6 knights of "universesite" the user says no universe and no character
    # Two items of the site the user said are one work: held out of what is learnt together
    And the user says the work "p4" of "universesite" and the work "p5" of "universesite" of "books" are one work
    And the background has run
    And the tags of "universesite" are counted and their vectors made, as the background does
    # The pairings are made of the characters the model gave: once more, over what it gave
    When the models of the fields of "universesite" are fitted, as after the quiet
    And the models of the fields of "universesite" are fitted, as after the quiet

  Scenario: A work of the universe is given its characters and its pairing; a work said of no universe none of one
    Then the work "p9" of "universesite" is given by the model the characters "fake:C1, fake:C2"
    # Kept for the filters in the index of the list, filled after the models: the filter of the list runs no model
    When the background has run
    Then the list's filters keep of the work "p9" of "universesite" the characters "fake:C1, fake:C2"
    And the work "p9" of "universesite" shows the character "fake:C1" named "Pilot"
    And the work "p9" of "universesite" is given the pairing "pair:fake:C1|fake:C2" alone, named "Pilot / Captain"
    # Beside the two it gives, no other character is guessed: no work was named with another (owner, 2026-12-01)
    And the work "p9" of "universesite" is offered no character beside them, more offering "oc:female" of no chance
    And the task of the characters of "universesite" holds "p4" and "p5" in one fold, each of its first 6 pilots and knights saying no only of what it may have
    # A universe the model gives a work lets it have the universe's characters, confirmed or not
    And the work "q9" of "universesite", if the model gives it the universe "U2" of "fake", has a character of "fake" to choose
    # Said to have no universe, a work has no characters of one: only its site's line, and the original characters
    # offered
    When the user answers on the works of "universesite":
      | work | field    | value | answer    |
      | q9   | universe |       | all named |
    Then the work "q9" of "universesite" has of its characters and pairings offers alone, its site's line "Knight/Princess" above
    And the work "p9" of "universesite" has above its characters its site's line "Pilot/Captain"

  Scenario: The user's own name of a character and of a universe over the catalogue's, shown everywhere in its place
    When the user names the entry "C1" of "fake" "Лётчица"
    Then the work "p9" of "universesite" shows the character "fake:C1" named "Лётчица"
    # Kept as the universe is read again from the catalogue, its characters made anew
    When the user adds the universe "U2" of "fake"
    Then the work "p9" of "universesite" shows the character "fake:C1" named "Лётчица"
    And the character "C1" of the universe "U2" of "fake" is named "Лётчица, Pilot" first
    When the user names the entry "U2" of "fake" "Флот"
    Then the universe "U2" of "fake" is listed named "Флот", its entry "Fleet"
    # Taken back: the catalogue's names again
    When the user takes back the name of the entry "C1" of "fake"
    And the user names the entry "U2" of "fake" ""
    Then the work "p9" of "universesite" shows the character "fake:C1" named "Pilot"
    And the universe "U2" of "fake" is listed with no name of the user's for its entry

  Scenario: A new work of the universe is offered its characters by how its texts name them; main or secondary, never both
    # A name of one word is a name written with a capital: the lower-case "captain" names nobody
    Given the extension sends the works of "universesite":
      | work | title       | tags  | annotation                                                                                     |
      | nc1  | The captain | space | The Captain commands. The Captain waits. The Captain sleeps, the captain of the guard does not |
    And the user says the work "nc1" of "universesite" is of the universe "U2" of "fake"
    And the tags of "universesite" are counted and their vectors made, as the background does
    # How often its texts name every character is counted for its candidates alone; the candidates wait for nothing,
    # a value the card gives never offered beside it
    When the models of the fields of "universesite" are fitted, as after the quiet
    And the background has run
    Then the characters given or offered to the work "nc1" of "universesite" are "fake:C1, fake:C2, oc:female, oc:male", none both
    # The likeliest first; after them those the model has no chance of — the original characters, no work was named
    # with them — the most named first
    And the characters offered to the work "nc1" of "universesite" are the likeliest first, then those of no chance
    And the character "fake:C2" offered to the work "nc1" of "universesite", if offered, is named 3 times by its texts
    And the character "fake:C2" offered to the work "nc1" of "universesite", if offered, is named "Captain"
    And the character "oc:male" offered to the work "nc1" of "universesite", if offered, is named 0 times by its texts
    # "…": the likeliest so many, then so many more of the rest the texts name three times at least, the most named
    # first, each once
    And more characters of the work "nc1" of "universesite" are the likeliest 1, then the 2 most named 3 times at least
    And the passages of the work "nc1" of "universesite" naming its "characters" "fake:C2" are of its annotation
    And the more values of the field "nope" of the work "nc1" of "universesite" are refused: no such field
    # The passages naming a pairing: those naming both its characters together, of a work the user said has both
    Given the extension sends the works of "universesite":
      | work | title   | tags  | annotation                                                       |
      | nc2  | Wingmen | space | The Pilot and the Captain fly together. The Captain lands alone. |
    And the user says the work "nc2" of "universesite" is of the universe "U2" of "fake"
    And the user answers on the works of "universesite":
      | work | field      | value   | answer |
      | nc2  | characters | fake:C1 | yes    |
      | nc2  | characters | fake:C2 | yes    |
    And the background has run
    When the tags of "universesite" are counted and their vectors made, as the background does
    And the background has run
    Then the passages of the work "nc2" of "universesite" naming its "pairings" "pair:fake:C1|fake:C2" are of its annotation
    # No work has a secondary character yet: nothing learnt, every character of the universe offered all the same
    And the "secondary-characters" offered to the work "nc1" of "universesite" are some, of no chance
    And the character "fake:C1" is offered to the work "nc1" of "universesite" as a secondary one by its names "Pilot, The Pilot", unless given as a main one
    When the user answers on the works of "universesite":
      | work | field      | value   | answer |
      | nc1  | characters | fake:C1 | yes    |
    And the background has run
    Then the work "nc1" of "universesite" has the "fake:C1" neither shown nor offered of its "secondary-characters"
    And the work "nc1" of "universesite" has the "fake:C2" shown or offered of its "secondary-characters", or shown of its "characters"
    # Said secondary, it leaves the main ones — the model's word yields to the user's; the answer tells the page of both
    When the user answers on the works of "universesite":
      | work | field                | value   | answer |
      | nc1  | secondary-characters | fake:C2 | yes    |
    Then the work "nc1" of "universesite" has the "fake:C2" neither shown nor offered of its "characters"
    And the answer tells the fields "secondary-characters, characters", the "characters" hiding "fake:C2"
    # Said main then, it is secondary no more: the earlier answer is taken back, not shown crossed out
    When the user answers on the works of "universesite":
      | work | field      | value   | answer |
      | nc1  | characters | fake:C2 | yes    |
    Then the work "nc1" of "universesite" shows the "fake:C2" of its "characters", not of its "secondary-characters"
    And the answer tells the "secondary-characters" with no answer on "fake:C2", hiding it
    # The original characters are many persons: in both
    When the user answers on the works of "universesite":
      | work | field      | value     | answer |
      | nc1  | characters | oc:female | yes    |
    And the background has run
    Then the work "nc1" of "universesite" has the "oc:female" shown or offered of its "secondary-characters"
    # Shown by the key of its words; its name, which the model reads, stays one language
    And the work "nc1" of "universesite" shows its "characters" "oc:female" by the key "standard:character.oc-female"
    And the work "nc1" of "universesite" shows its original character "oc:female" named as the model reads it
    # Every pair of the work's main characters is given or offered, a pair of characters added after the fitting too
    And every pair of the main characters of the work "nc1" of "universesite" and the original ones is given or offered, "pair:fake:C2|oc:female" among them

  Scenario: The universe of a fan fiction worked out as its characters are; all named, no other offered till taken back
    Given the extension sends the works of "universesite":
      | work | title       | tags  | annotation         |
      | f1   | Fleet tales | space | Ships of the fleet |
    And the user answers on the works of "universesite":
      | work | field | value      | answer |
      | f1   | kind  | fanfiction | yes    |
    And the background has run
    And the tags of "universesite" are counted and their vectors made, as the background does
    When the models of the fields of "universesite" are fitted, as after the quiet
    # Given when likely — beside U1, whose fandom "space" is f1's too —, else offered first
    Then the work "f1" of "universesite" is given the universe "U2" of "fake", or offered it first
    # A universe a work was named with is among the values a work is scored by once the facet is fitted again
    When the user adds the universe "U1" of "fake"
    And the user adds the universe "U3" of "fake"
    And the extension sends the works of "universesite":
      | work | title             | tags  | annotation             |
      | f2   | Other fleet tales | space | Ships of another fleet |
    And the user says the work "f2" of "universesite" is of the universe "U1" of "fake"
    And the models of the fields of "universesite" are fitted, as after the quiet
    # A universe of the dictionary no work was named with is never guessed: given nor offered
    Then the work "f1" of "universesite" is neither given nor offered the universe "U3" of "fake"
    # An answer is kept at once; the chances it changes are made as the work is read
    When the user says the work "f1" of "universesite" is of the universe "U2" of "fake"
    Then the work "f1" of "universesite" is given or offered the universe "U1" of "fake"
    When the user answers on the works of "universesite":
      | work | field    | value | answer    |
      | f1   | universe |       | all named |
    Then the work "f1" of "universesite" has its universes all named: "U2" of "fake" alone, nothing offered
    # The list keeps it so too, whatever the model gave it before: its card and its filters
    And the list keeps of the work "f1" of "universesite", given the universes "U1, U2" of "fake", the "U2" alone
    # Taken back, the others are offered again
    When the user answers on the works of "universesite":
      | work | field    | value | answer        |
      | f1   | universe |       | not all named |
    Then the work "f1" of "universesite" has its universes not all named
    And the work "f1" of "universesite" is given or offered the universe "U1" of "fake"
    And the user takes the universe "U1" of "fake" off its entry, confirmed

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
    Then the work "o1" of "universesite" shows its "kind" "alternative-history" by the key "standard:facet.kind.value.alternative-history"
    # Counted of the index of the list, written in the queue a second after the answer
    When the background has run
    Then the filter of the "kind" of "books" lists a value of the key "standard:facet.kind.value.realism"
    When the models of the fields of "universesite" are fitted, as after the quiet
    Then the universes offered to the work "o1" of "universesite" are none
    And the universes offered to the work "o2" of "universesite" are none
