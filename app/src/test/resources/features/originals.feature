Feature: An original given a universe has its characters to choose
  A work its site says is an original, never marked by the user, given a universe whose characters are read: the
  characters of the universe are then to be chosen on its screen and on the site's page alike - the model's chances of
  them by the rest of the work, and every one of them to be found by its name in the field of the characters. The
  characters learnt by the bilinear suggester, as the application's own, of a site of its own ("originalsite"): its
  models of its own works.

  Background:
    Given the fields of the site "originalsite" are learnt by "bilinear-2"
    And the user adds the universe "U2" of "fake"
    And the universe "U2 of fake" shows:
      | fact            | value |
      | characters read | yes   |
    # Works of the universe and as many of none, of half of each the user saying what characters they have and no other
    And the site "originalsite" has 12 works of each of:
      | work | title     | tags    | annotation                                   |
      | p#   | Pilots #  | space   | Pilots fly starships in orbit near planets # |
      | q#   | Knights # | dragons | A knight guards the princess in the castle # |
    And the user answers on the works "p1..p12" of "originalsite":
      | field    | value      | answer |
      | universe | U2 of fake | yes    |
    And the user answers on the works "p1..p6" of "originalsite":
      | field      | value   | answer    |
      | characters | fake:C1 | yes       |
      | characters | fake:C2 | yes       |
      | characters |         | all named |
    And the user answers on the works "q1..q6" of "originalsite":
      | field      | value | answer    |
      | characters |       | all named |
    And the index of the list of "books" written of what changed
    And the texts' vectors of "books" are encoded
    And the models of the fields of "originalsite" are fitted, as after the quiet

  @ci
  Scenario: An original given a universe has its characters to choose, by their chances and by their names
    # Of words of neither the universe's works nor the others': the universe is the user's word, not the model's
    When the extension sends the works of "originalsite":
      | work | title       | tags    | annotation                                 | fandoms             |
      | o1   | The courier | letters | A courier carries letters across the desert | originals:Originals |
    # The site's own value: neither the user's nor the model's
    Then the work "o1" of "originalsite" has of its fields:
      | what     | values |
      | answered | none   |
    And the work "o1" of "originalsite" has of its kind:
      | what                    | values   |
      | shown, not by the model | original |
    And the work "o1" of "originalsite" has of its universe:
      | what       | values     |
      | not likely | U2 of fake |
    When the user answers on the works "o1" of "originalsite":
      | field    | value      | answer |
      | universe | U2 of fake | yes    |
    Then the work "o1" of "originalsite" has to choose of the universe "U2 of fake" the characters "fake:C1, fake:C2", here and there
    When the background has run
    Then the work "o1" of "originalsite" has to choose of the universe "U2 of fake" the characters "fake:C1, fake:C2", here and there

  @ci
  Scenario: An original given a universe its characters were merged into has them to choose
    # The universe of the site's fandom, reading no characters, has the universe of the entry merged into it
    # (2026-11-23, of Harry Potter: the universe of the site's fandoms kept, the one of the entry merged)
    When the extension sends the works of "originalsite":
      | work | title       | tags  | annotation               | fandoms     |
      | f1   | The harbour | ships | Boats rest in the harbour | fleet:Fleet |
    Then the work "f1" of "originalsite" has of its universe:
      | what    | values                       |
      | drafted | fandom fleet of originalsite |
    And the universe "fandom fleet of originalsite" shows:
      | fact            | value |
      | characters read | no    |
    And the fandoms of "originalsite" are of the universes:
      | fandom | universe |
      | fleet  | Harbour  |
    When the user relates the universes:
      | universe   | relation    | other                        |
      | U2 of fake | merged into | fandom fleet of originalsite |
    Then the universe "U2 of fake" shows:
      | fact   | value |
      | listed | no    |
    And the universe "Harbour" shows:
      | fact            | value |
      | characters read | yes   |
    When the extension sends the works of "originalsite":
      | work | title       | tags    | annotation                                 | fandoms             |
      | o2   | The courier | letters | A courier carries letters across the desert | originals:Originals |
    And the user answers on the works "o2" of "originalsite":
      | field    | value   | answer |
      | universe | Harbour | yes    |
    And the background has run
    Then the work "o2" of "originalsite" has to choose of the universe "Harbour" the characters "fake:C1, fake:C2", here and there
