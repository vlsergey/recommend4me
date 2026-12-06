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
    Given the dictionary has no universe of an entry of "fake"
    And the extension sends the works of "draftsite":
      | work | title   | tags  | pairings              |
      | g1   | Wingmen | space | Space Pilot & Captain |
    Then the work "g1" of "draftsite" has no character "fake:C1"
    # The universe added: its pilot is stated to be the site's "Space Pilot"
    When the user adds the universe "U2" of "fake"
    And the extension sends the works of "draftsite":
      | work | title         | tags  | pairings              |
      | g2   | Wingmen again | space | Space Pilot & Captain |
    Then the works "g1, g2" of "draftsite" are drafted the character "fake:C1" and the universe "U2" of "fake", of the site's "Space Pilot"
    # The captain has no tag of the site in the catalogue
    And the character "fake:C2" of the work "g1" of "draftsite" is not drafted
    And the layer drafts the work "g1" of "draftsite" the character "fake:C1" and the universe "U2" of "fake"
    # A pairing of the dictionary's characters, none kept, no work of the index holding it
    And the pairing of the characters "fake:C1" and "fake:C2" is told by its key alone, of the characters "Pilot, Captain"
    When the background has run
    Then none of the works "g1, g2" of "draftsite" is to mark by that pairing
    And the cards of the works "g2, g1" of "draftsite" by that pairing come in that order, the last of the line "Space Pilot & Captain", answered by none
    # Yes: the pairing the work's, its two characters its main ones; not clear: nothing written, asked no more
    When the user answers yes on the work "g1" of "draftsite" by that pairing
    And the user answers unknown on the work "g2" of "draftsite" by that pairing
    Then the user said the work "g1" of "draftsite" has that pairing and the characters "fake:C1, fake:C2"
    And the user said nothing of the "pairings" of the work "g2" of "draftsite"
    And none of the works "g1, g2" of "draftsite" is to mark by that pairing
    And in every order the works "g1, g2" of "draftsite" are answered "yes, unknown" by that pairing
    And that pairing counts 1 yes, 0 no and 1 not clear more
    And that pairing is listed among every pairing as it is told alone
    And the cards of the works "g1, g2" of "draftsite" by that pairing are answered "yes, unknown"
    # No: answered so, the characters as they were
    When the user answers no on the work "g2" of "draftsite" by that pairing
    Then the user said the work "g2" of "draftsite" has not that pairing
    And the user said nothing of the "characters" of the work "g2" of "draftsite"
    # The model of the pairings learnt of the user's words
    When the index of the list of "books" written of what changed
    And the texts' vectors of "books" are encoded
    And the background has run
    Then the cards of the works "g1, g2" of "draftsite" by that pairing tell a chance each
    And in every order the works "g1, g2" of "draftsite" are answered "yes, no" by that pairing
    # Taken back: neither answered, nor to mark once the index is written again
    When the user takes back the answers on the works "g1, g2" of "draftsite" by that pairing
    And the user answers on the works of "draftsite":
      | work | field      | value   | answer     |
      | g1   | characters | fake:C1 | taken back |
      | g1   | characters | fake:C2 | taken back |
    And the background has run
    Then none of the works "g1, g2" of "draftsite" is to mark nor answered on by that pairing
    # The drafts follow the site's page
    Given the extension sends the works of "draftsite":
      | work | title         | tags  | pairings              |
      | g3   | Wingmen third | space | Space Pilot & Captain |
    Then the work "g3" of "draftsite" is drafted the character "fake:C1" of the site's "Space Pilot"
    When the extension sends the works of "draftsite":
      | work | title         | tags  | pairings            |
      | g3   | Wingmen third | space | Captain & Navigator |
    Then the character "fake:C1" of the work "g3" of "draftsite" is not drafted
    And the layer drafts the works "g3" of "draftsite" nothing
    # Taken away, the pilot stays so, whatever the dictionary does
    When the user answers on the works of "draftsite":
      | work | field      | value   | answer |
      | g1   | characters | fake:C1 | no     |
    And the background has run
    And the user adds the universe "U2" of "fake"
    And the background has run
    Then the character "fake:C1" of the work "g1" of "draftsite" is shown removed, not drafted
    # The user's yes is the user's word
    When the user answers on the works of "draftsite":
      | work | field      | value   | answer |
      | g2   | characters | fake:C1 | yes    |
    And the background has run
    Then the character "fake:C1" of the work "g2" of "draftsite" is shown confirmed, not drafted
    # The entry gone, its drafts go too
    When the user takes the universe "U2" of "fake" off its entry, confirmed
    Then the work "g2" of "draftsite" is drafted of the universe "U2" of "fake" no more
    And the layer drafts the works "g1, g2" of "draftsite" nothing
