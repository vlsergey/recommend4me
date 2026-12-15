@ci
Feature: The pieces of the texts and the search by meaning
  The chapters' full-text vectors are made by the task of the chapters, by the centre of the site's chapters, and its
  texts searched by meaning by the centre of each — a constant of the site kept in its plugin's configuration
  (full-text-centre/piecesite.yml); a search finds the works by the full-text vectors: the work whose chapter says the
  line's words together above the one that says them apart, and the place of them found as the work is shown, of the
  pieces of the windows around its passage read then (docs/search.md). The type "pieces" and its site "piecesite" are
  the scenario's own.

  Scenario: The place of a line found of the pieces read as a work is shown
    Given the site "piecesite" has 5 works "spc" of 12 chapters, the third of the first saying "маяки рифов бухта" together four times and of the second apart
    And the site "piecesite" has the work "spcline" of no chapter, its line of characters "Pilot/Captain"
    # The chapters' full-text vectors made by the site's centre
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
