@ci
Feature: Characters and a universe drafted of a site's words by the dictionary, the user's word over them
  A work is drafted, as it is read, the characters and the universe the dictionary's entries state the site's words the
  tags of: a name of the site's line of friends ("Space Pilot & Captain") the catalogue states as its tag of a
  character. Drafted of the layer, kept nowhere: of a work read before the entry was added as of one read after, no
  more once the page names it not or the entry is taken off its universe. A pairing of the dictionary's characters is
  told by its key alone; the works to mark by it, as the index of the list holds them, are answered yes - the pairing
  the work's, its two characters its main ones -, not clear - nothing written, asked no more - or no, counted of the
  pairing, and taken back. The user's word over a draft: a value taken away stays so, a yes is the user's. Of a site of
  its own ("draftsite").

  Scenario: The pilot drafted of the site's line by the dictionary, a pairing of the dictionary marked, the user's word over the drafts
    Given no universe is of an entry of the catalogue "fake"
    And the extension sends the works of "draftsite":
      | work | title   | tags  | pairings              |
      | g1   | Wingmen | space | Space Pilot & Captain |
    Then the work "g1" of "draftsite" shows none of its characters:
      | Pilot |
    # The universe added: its pilot is stated to be the site's "Space Pilot"; the captain's tag of the site, "Space
    # Captain", the line names not
    When the user adds the universe "U2" of "fake"
    And the extension sends the works of "draftsite":
      | work | title         | tags  | pairings              |
      | g2   | Wingmen again | space | Space Pilot & Captain |
    Then the work "g1" of "draftsite" shows its characters:
      | Pilot | by Space Pilot, likely |
    And the work "g2" of "draftsite" shows its characters:
      | Pilot | by Space Pilot, likely |
    And the work "g1" of "draftsite" shows among its universe:
      | Fleet | by Space Pilot |
    And the work "g2" of "draftsite" shows among its universe:
      | Fleet | by Space Pilot |
    And the work "g1" of "draftsite" has of its characters:
      | what    | values  |
      | drafted | fake:C1 |
    And the work "g1" of "draftsite" has of its universe:
      | what    | values     |
      | drafted | U2 of fake |
    # A pairing of the dictionary's characters, none kept, no work of the index holding it
    And the pairing "pair:fake:C1|fake:C2" shows:
      | fact                     | value                |
      | key                      | pair:fake:C1\|fake:C2 |
      | characters               | Captain, Pilot       |
      | universes                | Fleet                |
    When the background has run
    Then the works of "draftsite" to mark by the pairing "pair:fake:C1|fake:C2" are, in every order:
      | work | listed     |
      | g1   | not listed |
      | g2   | not listed |
    And the cards to mark by the pairings "pair:fake:C1|fake:C2" show the works of "draftsite":
      | work | answer | site's line           |
      | g2   | none   |                       |
      | g1   | none   | Space Pilot & Captain |
    # Yes: the pairing the work's, its two characters its main ones; not clear: nothing written, asked no more
    When the user marks the works of "draftsite" by the pairing "pair:fake:C1|fake:C2":
      | work | answer  |
      | g1   | yes     |
      | g2   | unclear |
    Then the work "g1" of "draftsite" has of its pairings:
      | what     | values                |
      | answered | pair:fake:C1\|fake:C2 |
    And the work "g1" of "draftsite" has of its characters:
      | what     | values           |
      | answered | fake:C1, fake:C2 |
    And the user said nothing of the "pairings" of the work "g2" of "draftsite"
    And the works of "draftsite" to mark by the pairing "pair:fake:C1|fake:C2" are, in every order:
      | work | listed           |
      | g1   | answered yes     |
      | g2   | answered unclear |
    And the pairing "pair:fake:C1|fake:C2" shows:
      | fact                     | value    |
      | yes since                | 1        |
      | no since                 | 0        |
      | not clear since          | 1        |
      | in the list of pairings  | the same |
    And the cards to mark by the pairings "pair:fake:C1|fake:C2" show the works of "draftsite":
      | work | answer  |
      | g1   | yes     |
      | g2   | unclear |
    # No: answered so, the characters as they were
    When the user marks the works of "draftsite" by the pairing "pair:fake:C1|fake:C2":
      | work | answer |
      | g2   | no     |
    Then the work "g2" of "draftsite" has of its pairings:
      | what                    | values                |
      | answered, the work has not | pair:fake:C1\|fake:C2 |
    And the user said nothing of the "characters" of the work "g2" of "draftsite"
    # The model of the pairings learnt of the user's words
    When the background has run
    And the texts' vectors of "books" are encoded
    And the background has run
    Then the cards to mark by the pairings "pair:fake:C1|fake:C2" show the works of "draftsite":
      | work | chance |
      | g1   | some   |
      | g2   | some   |
    And the works of "draftsite" to mark by the pairing "pair:fake:C1|fake:C2" are, in every order:
      | work | listed       |
      | g1   | answered yes |
      | g2   | answered no  |
    # Taken back: neither answered, nor to mark once the index is written again
    When the user marks the works of "draftsite" by the pairing "pair:fake:C1|fake:C2":
      | work | answer     |
      | g1   | taken back |
      | g2   | taken back |
    And the user answers on the works of "draftsite":
      | work | field      | value   | answer     |
      | g1   | characters | fake:C1 | taken back |
      | g1   | characters | fake:C2 | taken back |
    And the background has run
    Then the works of "draftsite" to mark by the pairing "pair:fake:C1|fake:C2" are, in every order:
      | work | listed     |
      | g1   | not listed |
      | g2   | not listed |
    # The drafts follow the site's page
    Given the extension sends the works of "draftsite":
      | work | title         | tags  | pairings              |
      | g3   | Wingmen third | space | Space Pilot & Captain |
    Then the work "g3" of "draftsite" shows among its characters:
      | Pilot | by Space Pilot |
    When the extension sends the works of "draftsite":
      | work | title         | tags  | pairings            |
      | g3   | Wingmen third | space | Captain & Navigator |
    Then the work "g3" of "draftsite" has of its characters:
      | what    | values |
      | drafted | none   |
    And the work "g3" of "draftsite" has of its universe:
      | what    | values |
      | drafted | none   |
    # Taken away, the pilot stays so, whatever the dictionary does
    When the user answers on the works of "draftsite":
      | work | field      | value   | answer |
      | g1   | characters | fake:C1 | no     |
    And the background has run
    And the user adds the universe "U2" of "fake"
    And the background has run
    Then the work "g1" of "draftsite" shows among its characters:
      | Pilot | crossed out |
    And the work "g1" of "draftsite" has of its characters:
      | what    | values |
      | drafted | none   |
    # The user's yes is the user's word
    When the user answers on the works of "draftsite":
      | work | field      | value   | answer |
      | g2   | characters | fake:C1 | yes    |
    And the background has run
    Then the work "g2" of "draftsite" shows among its characters:
      | Pilot | confirmed |
    And the work "g2" of "draftsite" has of its characters:
      | what    | values |
      | drafted | none   |
    # The entry gone, its drafts go too
    When the user takes the universe "U2 of fake" off its entry, confirmed
    Then the work "g2" of "draftsite" has of its universe:
      | what    | values |
      | drafted | none   |
    And the work "g1" of "draftsite" has of its universe:
      | what    | values |
      | drafted | none   |
    And the work "g1" of "draftsite" has of its characters:
      | what    | values |
      | drafted | none   |
    And the work "g2" of "draftsite" has of its characters:
      | what    | values |
      | drafted | none   |

  Scenario: A romantic line of two characters of the dictionary drafts their pairing, the user's word over it
    Given no universe is of an entry of the catalogue "fake"
    And the user adds the universe "U2" of "fake"
    And the extension sends the works of "draftsite":
      | work | title         | tags  | pairings                  |
      | g4   | Wing and wing | space | Space Pilot/Space Captain |
    Then the work "g4" of "draftsite" has of its pairings:
      | what    | values                |
      | drafted | pair:fake:C1\|fake:C2 |
    And the work "g4" of "draftsite" has of its characters:
      | what    | values           |
      | drafted | fake:C1, fake:C2 |
    # Said and taken back: the draft as it was
    When the user answers on the works of "draftsite":
      | work | field    | value                 | answer |
      | g4   | pairings | pair:fake:C1\|fake:C2 | yes    |
    Then the work "g4" of "draftsite" has of its pairings:
      | what     | values                |
      | answered | pair:fake:C1\|fake:C2 |
    When the user answers on the works of "draftsite":
      | work | field    | value                 | answer     |
      | g4   | pairings | pair:fake:C1\|fake:C2 | taken back |
    Then the user said nothing of the "pairings" of the work "g4" of "draftsite"
    And the work "g4" of "draftsite" has of its pairings:
      | what    | values                |
      | drafted | pair:fake:C1\|fake:C2 |
