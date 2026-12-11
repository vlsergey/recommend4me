Feature: Two characters made one, both kept, and parted again as they were
  A character the user - or an AI agent, by the same API - says is one with another is merged into it as a relation,
  not by a merge of their data (owner, 2026-12-10): it keeps its number, its entries and the answers given on it, and
  whatever reads the works' characters reads it as its main one - the screen of a work and the extension show the main
  one, the characters merged into it named in its chip's title, the models learn a work answered on it as having the
  main one, a pairing of it as the pairing of the main one, a pairing of the two as none. Parted, it is exactly what it
  was. Never a chain: merged into a character merged into another, it goes into that other, and the characters merged
  into it go with it. A merge shows what it will do before it is done. The sailors of the twin harbour, each an entry of
  its own: Ada Reed and Ada Rid, two entries of one woman; Bo Lane; Cy Moor.

  Background:
    Given the user adds the universe "U7" of "fake"

  Scenario: The user merges a character into another, shown first what it does, and parts it again
    Given the extension sends the works of "site":
      | work  | title             |
      | sail1 | The harbour light |
      | sail2 | Two of a kind     |
    And the user answers on the works "sail1, sail2" of "site":
      | field    | value      | answer |
      | universe | U7 of fake | yes    |
    And the user answers on the works "sail1" of "site":
      | field      | value                 | answer |
      | characters | fake:H2               | yes    |
      | characters | fake:H3               | yes    |
      | pairings   | pair:fake:H2\|fake:H3 | yes    |
    And the user answers on the works "sail2" of "site":
      | field      | value                 | answer |
      | characters | fake:H1               | yes    |
      | characters | fake:H2               | yes    |
      | pairings   | pair:fake:H1\|fake:H2 | yes    |
    Then merging the character "fake:H2" into "fake:H1" would show:
      | shown as              | Ada Reed |
      | asked, merged already | none     |
      | going with it         | none     |
      | works                 | 2        |
    When the user merges the character "fake:H2" into "fake:H1"
    # The answers on Ada Rid read as Ada Reed's, her pairing with Bo Lane as Ada Reed's; of the work answered on both,
    # one Ada Reed, and the pairing of the two no pairing at all
    Then the work "sail1" of "site" has of its characters:
      | what                        | values           |
      | answered                    | Ada Reed, Bo Lane |
      | merged into it of Ada Reed  | Ada Rid          |
    And the work "sail1" of "site" has of its pairings:
      | what     | values                |
      | answered | pair:fake:H1\|fake:H3 |
    And the work "sail2" of "site" has of its characters:
      | what     | values   |
      | answered | Ada Reed |
    And the work "sail2" of "site" has of its pairings:
      | what     | values |
      | answered | none   |
    And the entry "U7" of "fake" shows among its characters:
      | character | merged into |
      | H1        | none        |
      | H2        | Ada Reed    |
    # Parted, everything is as it was, the answers given on Ada Rid hers again
    When the user parts the character "fake:H2" from the one it is merged into
    Then the work "sail1" of "site" has of its characters:
      | what                       | values           |
      | answered                   | Ada Rid, Bo Lane |
      | merged into it of Ada Rid  | none             |
    And the work "sail1" of "site" has of its pairings:
      | what     | values                |
      | answered | pair:fake:H2\|fake:H3 |
    And the work "sail2" of "site" has of its characters:
      | what     | values            |
      | answered | Ada Reed, Ada Rid |
    And the work "sail2" of "site" has of its pairings:
      | what     | values                |
      | answered | pair:fake:H1\|fake:H2 |
    And the entry "U7" of "fake" shows among its characters:
      | character | merged into |
      | H2        | none        |

  Scenario: The user's answer on the main character of a work takes the place of the answers on those merged into it
    Given the extension sends the works of "site":
      | work  | title         |
      | sail3 | Low tide      |
    And the user answers on the works "sail3" of "site":
      | field      | value      | answer |
      | universe   | U7 of fake | yes    |
      | characters | fake:H2    | yes    |
    When the user merges the character "fake:H2" into "fake:H1"
    And the user answers on the works "sail3" of "site":
      | field      | value   | answer     |
      | characters | fake:H1 | taken back |
    Then the work "sail3" of "site" has of its characters:
      | what     | values |
      | answered | none   |
    When the user parts the character "fake:H2" from the one it is merged into
    Then the work "sail3" of "site" has of its characters:
      | what     | values |
      | answered | none   |

  Scenario: No chain: a character merged into one merged into another goes into that other, with those merged into it
    When the user merges the character "fake:H2" into "fake:H1"
    Then merging the character "fake:H1" into "fake:H3" would show:
      | shown as              | Bo Lane |
      | asked, merged already | none    |
      | going with it         | Ada Rid |
    When the user merges the character "fake:H1" into "fake:H3"
    Then merging the character "fake:H4" into "fake:H2" would show:
      | shown as              | Bo Lane |
      | asked, merged already | Ada Rid |
      | going with it         | none    |
    When the user merges the character "fake:H4" into "fake:H2"
    Then the entry "U7" of "fake" shows among its characters:
      | character | merged into |
      | H1        | Bo Lane     |
      | H2        | Bo Lane     |
      | H3        | none        |
      | H4        | Bo Lane     |
    And merging the character "fake:H3" into "fake:H2" is refused as merging it into itself
    And merging the character "fake:H3" into "fake:H3" is refused as merging it into itself
    When the user parts the character "fake:H1" from the one it is merged into
    And the user parts the character "fake:H2" from the one it is merged into
    And the user parts the character "fake:H4" from the one it is merged into
    Then the entry "U7" of "fake" shows among its characters:
      | character | merged into |
      | H1        | none        |
      | H2        | none        |
      | H4        | none        |

  Scenario: An AI agent merges two characters over HTTP and parts them again, as the user does
    Given the extension sends the works of "site":
      | work  | title      |
      | sail4 | Open water |
    And the user answers on the works "sail4" of "site":
      | field      | value      | answer |
      | universe   | U7 of fake | yes    |
      | characters | fake:H4    | yes    |
    When an AI agent merges the character "fake:H4" into "fake:H3" over HTTP, told it is shown as "Bo Lane"
    Then the work "sail4" of "site" has of its characters:
      | what                      | values  |
      | answered                  | Bo Lane |
      | merged into it of Bo Lane | Cy Moor |
    When an AI agent parts the character "fake:H4" over HTTP
    Then the work "sail4" of "site" has of its characters:
      | what     | values  |
      | answered | Cy Moor |

  Scenario: The page of a pairing, the list of the pairings and the cards to mark read a character merged as its main one
    Given the extension sends the works of "site":
      | work  | title          |
      | sail5 | Harbour lights |
      | sail6 | Three on deck  |
      | sail7 | Fog bank       |
    And the user answers on the works "sail5, sail6, sail7" of "site":
      | field    | value      | answer |
      | universe | U7 of fake | yes    |
    And the user answers on the works "sail5" of "site":
      | field    | value                 | answer |
      | pairings | pair:fake:H1\|fake:H3 | no     |
      | pairings | pair:fake:H1\|fake:H4 | yes    |
    And the user answers on the works "sail6" of "site":
      | field    | value                 | answer |
      | pairings | pair:fake:H1\|fake:H3 | yes    |
      | pairings | pair:fake:H3\|fake:H4 | yes    |
    And the user marks the works of "site" by the pairing "pair:fake:H1|fake:H4":
      | work  | answer  |
      | sail7 | unclear |
    And the background has run
    Then the pairing "pair:fake:H1|fake:H3" shows:
      | said of      | 1 works |
      | not clear of | 0 works |
    # Cy Moor read as Bo Lane: her pairing with Ada Reed is Ada Reed's with Bo Lane, one pairing on every page - the
    # list too, before the background writes its index anew -, the newest word of a work said of both standing, and
    # the pairing of the two no pairing at all
    When the user merges the character "fake:H4" into "fake:H3"
    Then the pairing "pair:fake:H1|fake:H3" shows:
      | characters              | Ada Reed, Bo Lane |
      | said of                 | 2 works           |
      | not clear of            | 1 works           |
      | in the list of pairings | the same          |
    And the pairing "pair:fake:H1|fake:H4" shows:
      | key     | pair:fake:H1\|fake:H3 |
      | said of | 2 works               |
    And the pairing "pair:fake:H3|fake:H4" shows:
      | said of | 0 works |
    And the screen of the pairings lists no "pair:fake:H1|fake:H4"
    And the screen of the pairings lists no "pair:fake:H3|fake:H4"
    And the cards to mark by the pairings "pair:fake:H1|fake:H3" show the works of "site":
      | work  | answer  |
      | sail5 | yes     |
      | sail6 | yes     |
      | sail7 | unclear |
    And the cards to mark by the pairings "pair:fake:H1|fake:H4" show the works of "site":
      | work  | answer  |
      | sail5 | yes     |
      | sail7 | unclear |
    And the cards to mark by the pairings "pair:fake:H3|fake:H4" show the works of "site":
      | work  | answer |
      | sail6 | none   |
    # A work marked by the pairing as it was asked for is marked by the pairing of the main ones
    When the user marks the works of "site" by the pairing "pair:fake:H1|fake:H4":
      | work  | answer |
      | sail7 | yes    |
    Then the cards to mark by the pairings "pair:fake:H1|fake:H3" show the works of "site":
      | work  | answer |
      | sail7 | yes    |
    # Parted, each pairing is what it was, but the word given on the pairing of the main ones
    When the user parts the character "fake:H4" from the one it is merged into
    Then the pairing "pair:fake:H1|fake:H3" shows:
      | said of      | 2 works |
      | not clear of | 0 works |
    And the pairing "pair:fake:H1|fake:H4" shows:
      | key                     | pair:fake:H1\|fake:H4 |
      | said of                 | 1 works               |
      | not clear of            | 0 works               |
      | in the list of pairings | the same              |
    And the pairing "pair:fake:H3|fake:H4" shows:
      | said of                 | 1 works  |
      | in the list of pairings | the same |
    And the cards to mark by the pairings "pair:fake:H1|fake:H3" show the works of "site":
      | work  | answer |
      | sail5 | no     |
      | sail6 | yes    |
      | sail7 | yes    |
