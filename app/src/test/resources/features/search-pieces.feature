Feature: The pieces of the texts and the search by meaning
  The centre of the windows and the projection of the pieces are learnt of the type's chapters; the chapters'
  full-text vectors and pieces are made by the stage of the chapters as it is set at nought by them; a search finds
  the works by the full-text vectors and reads their pieces: the work whose chapter says the line's words together
  above the one that says them apart, the place of them found (docs/search.md). The type "pieces" and its site
  "piecesite" are the scenario's own: the projection learnt sets every stage of every work of its type at nought.

  Scenario: The pieces of the chapters made by the projection learnt, the place of a line found by them, the centre learnt anew
    Given the site "piecesite" has 5 works "spc" of 12 chapters, the third of the first saying "маяки рифов бухта" together four times and of the second apart
    And the site "piecesite" has the work "spcline" of no chapter, its line of characters "Pilot/Captain"
    When the projection of the pieces of "pieces" is learnt
    Then every chapter of the 5 works "spc" of "piecesite" has its pieces, the third of the first a code of each of its words
    When the user searches "pieces" for "маяки рифов бухта", unreranked
    Then the work "spc1" of "piecesite" is found by its part "part:c3", the words marked at "100, 101, 102"
    And the pieces of the work "spc1" of "piecesite" weigh more than those of the work "spc2"
    And the window of the work "spc1" of "piecesite" nearest by meaning to "маяки рифов бухта" reads it
    And the text "pairings" of the work "spcline" of "piecesite" has 2 codes of pieces
    And the work "spcline" of "piecesite" is found by meaning by "Pilot Captain"
    When the site "piecesite" has the work "spcline" of no chapter, its line of characters ""
    And the background has run
    Then the text "pairings" of the work "spcline" of "piecesite" has no pieces
    And the work "spcline" of "piecesite" is not found by meaning by "Pilot Captain"
    And the centre of the windows of "pieces" is noted
    When a search reads of "pieces" twice the windows its centre was learnt with, but one
    Then the centre of the windows of "pieces" is not to be learnt anew
    When a search reads of "pieces" twice the windows its centre was learnt with
    Then the centre of the windows of "pieces" is to be learnt anew
    When the background has run
    Then the centre of the windows of "pieces" is not the one noted
