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
    Then the pieces of the works of "piecesite" are:
      | work                         | text          | codes |
      | spc1, spc2, spc3, spc4, spc5 | every chapter | made  |
      | spc1                         | chapter 3     | 210   |
      | spcline                      | pairings      | 2     |
    And the search of "pieces" by "маяки рифов бухта", unreranked, finds:
      | work | found by meaning | in      | marked        | its window nearest | its pieces weigh above |
      | spc1 | yes              | part:c3 | 100, 101, 102 | reads the line     | spc2                   |
    And the search of "pieces" by "Pilot Captain", unreranked, finds:
      | work    | found by meaning |
      | spcline | yes              |
    When the site "piecesite" has the work "spcline" of no chapter, its line of characters ""
    And the background has run
    Then the pieces of the works of "piecesite" are:
      | work    | text     | codes |
      | spcline | pairings | none  |
    And the search of "pieces" by "Pilot Captain", unreranked, finds:
      | work    | found by meaning |
      | spcline | no               |
    And the centre of the windows of "pieces" goes:
      | as                                                           | the centre           |
      | a search reads twice the windows it was learnt with, but one | stays                |
      | a search reads twice the windows it was learnt with          | is to be learnt anew |
      | the background has run                                       | is learnt anew       |
