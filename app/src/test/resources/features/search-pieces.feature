@ci
Feature: The pieces of the texts and the search by meaning
  The centre of the windows is learnt of the type's chapters; the chapters' full-text vectors are made by the task of
  the chapters as it requires every chapter anew; a search finds the works by the full-text vectors: the work whose
  chapter says the line's words together above the one that says them apart, and the place of them found as the work is
  shown, of the pieces of the windows around its passage read then (docs/search.md). The type "pieces" and its site
  "piecesite" are the scenario's own: the centre learnt requires every chapter of its type encoded anew.

  Scenario: The place of a line found of the pieces read as a work is shown, the centre learnt anew
    Given the site "piecesite" has 5 works "spc" of 12 chapters, the third of the first saying "маяки рифов бухта" together four times and of the second apart
    And the site "piecesite" has the work "spcline" of no chapter, its line of characters "Pilot/Captain"
    # The centre of the windows learnt of the type's chapters, and the chapters' full-text vectors made by it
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
