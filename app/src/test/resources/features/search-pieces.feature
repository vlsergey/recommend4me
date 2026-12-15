@ci
Feature: The pieces of the texts and the search by meaning
  The centre of the windows and the projection of the pieces are learnt of the type's chapters; the chapters'
  full-text vectors and pieces are made by the task of the chapters as either requires every chapter anew; a search finds
  the works by the full-text vectors and reads their pieces: the work whose chapter says the line's words together
  above the one that says them apart, the place of them found (docs/search.md). The type "pieces" and its site
  "piecesite" are the scenario's own: the projection learnt requires every chapter of its type encoded anew.

  Scenario: The pieces of the chapters made by the projection learnt, the place of a line found by them, the centre learnt anew
    Given the site "piecesite" has 5 works "spc" of 12 chapters, the third of the first saying "маяки рифов бухта" together four times and of the second apart
    And the site "piecesite" has the work "spcline" of no chapter, its line of characters "Pilot/Captain"
    # The projection of the pieces learnt of the type's chapters, and the chapters' pieces made by it
    When the background has run
    Then the search of "pieces" by "маяки рифов бухта", unreranked, finds:
      | work | found | in      | marked            | its snippet    | above |
      | spc1 | yes   | part:c3 | маяки рифов бухта | reads the line | spc2  |
    And the search of "pieces" by "Pilot Captain", unreranked, finds:
      | work    | found |
      | spcline | yes   |
    When the site "piecesite" has the work "spcline" of no chapter, its line of characters ""
    And the background has run
    Then the search of "pieces" by "Pilot Captain", unreranked, finds:
      | work    | found |
      | spcline | no    |
    And the centre of the windows of "pieces" goes, searched by "маяки рифов бухта":
      | as                                                                           | the centre           |
      | a search by meaning reads the windows it was learnt with                     | stays                |
      | the site has its works again twice over, and a search by meaning reads them  | is to be learnt anew |
      | the background has run                                                       | is learnt anew       |
