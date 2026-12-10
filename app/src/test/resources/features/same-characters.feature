Feature: One character in two entries of Wikidata
  Wikidata often has two items for one character, said the same as each other (P460): a hero and the person behind the
  mask, a pseudonym and its bearer, a form and the one taking it. Two such entries of a universe, each the other's only
  one there, are one character (#158; owner, 2026-12-09), shown by its real name — the item whose label is made of its
  own given and family names —, going by the other's names too; the answers on works given on the other moved to it.
  The user parts them — the one merged a character of its own again, the answers staying with the one kept —, makes
  the other one the character, the answers moving to it, or lets Wikidata decide again. Wikidata answers
  as it would of the universe of Marvel — Spider-Man and Peter Parker said the same, both of the names Peter, Benjamin
  and Parker, Peter named Peter Parker, of some of them — and of the Norse mythology, a universe of its own whose Loki is
  said the same as Loki of Marvel.

  Background:
    Given the site answers "https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels%7Cdescriptions&ids=Q931597&languages=ru%7Cen%7Cmul" with the page saved as "catalogue-wikidata/answers/same/marvel.json"
    And the site answers "https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels%7Cdescriptions&ids=Q128285&languages=ru%7Cen%7Cmul" with the page saved as "catalogue-wikidata/answers/same/norse.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "|wdt:P1434)* wd:Q931597 ." with the answer saved as "catalogue-wikidata/answers/same/marvel-parts.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "|wdt:P1434)* wd:Q128285 ." with the answer saved as "catalogue-wikidata/answers/same/norse-parts.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "VALUES ?part { wd:Q931597 }" with the answer saved as "catalogue-wikidata/answers/same/marvel-entries.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "VALUES ?part { wd:Q128285 }" with the answer saved as "catalogue-wikidata/answers/same/norse-entries.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?p ?v WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?class WHERE" with the answer saved as "catalogue-wikidata/answers/same/classes.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?class ?super WHERE" with the answer saved as "catalogue-wikidata/answers/classes-above.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?class ?name WHERE" with the answer saved as "catalogue-wikidata/answers/class-names.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?sex WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?original WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?same WHERE" with the answer saved as "catalogue-wikidata/answers/same/same-as.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?prop ?name ?label WHERE" with the answer saved as "catalogue-wikidata/answers/same/given-and-family-names.json"
    # What is left of either universe's queries, every entry a fictional human, is of the names of its entries, the
    # first of them named
    And the site answers the query to "https://query.wikidata.org/sparql" holding "VALUES ?c { wd:Q79037 " with the answer saved as "catalogue-wikidata/answers/same/marvel-names.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "VALUES ?c { wd:Q133147 }" with the answer saved as "catalogue-wikidata/answers/same/norse-names.json"
    And the user adds the universe "Q931597" of "wikidata"
    And the user adds the universe "Q128285" of "wikidata"
    And the extension sends the works of "site":
      | work  | title             |
      | same1 | The web and the mask |
      | same2 | A friendly neighbour |
    And the user answers on the works "same1, same2" of "site":
      | field    | value                | answer |
      | universe | Q931597 of wikidata  | yes    |
    # Answered on the hero's own entry, as before the two were one
    And the user answers on the works "same1" of "site":
      | field      | value                                     | answer |
      | characters | wikidata:Q79037                           | yes    |
      | characters | wikidata:Q1748604                         | yes    |
      | pairings   | pair:wikidata:Q1748604\|wikidata:Q79037   | yes    |

  Scenario: The hero and the person behind the mask are one character, shown by the real name, the answers on the hero counted
    Then the entry "Q931597" of "wikidata" shows among its characters:
      | character  | the same as | shown as   | parted or merged by |
      | Q79037     | Q135186181  | Q135186181 | the catalogue       |
      | Q135186181 | Q79037      | none       | the catalogue       |
      | Q1748604   | none        | none       | none                |
    # Loki of Marvel and Loki of the myths are of two universes: two characters
    And the entry "Q128285" of "wikidata" shows among its characters:
      | character | the same as | shown as |
      | Q133147   | none        | none     |
    And the work "same1" of "site" has of its characters:
      | what                        | values                         |
      | answered                    | Питер Паркер, Локи             |
      | name of wikidata:Q135186181 | Питер Паркер                   |
      | not shown                   | Человек-паук                   |
    And the work "same1" of "site" has of its pairings:
      | what     | values                                    |
      | answered | pair:wikidata:Q135186181\|wikidata:Q1748604 |
    # The hero's names find the character, on the screen and on the site's page alike
    And the search of the characters of the work "same2" of "site" offers, here and there:
      | typed        | offered      |
      | Человек-паук | Питер Паркер |
      | Паркер       | Питер Паркер |
    When the background has run
    Then the list of the works of "site", a value of a field shown alone, lists:
      | field      | value                | work  | listed |
      | characters | wikidata:Q135186181  | same1 | yes    |
    # The answer taken back on the character shown takes back the one given on the hero
    When the user answers on the works "same1" of "site":
      | field      | value               | answer     |
      | characters | wikidata:Q135186181 | taken back |
    Then the work "same1" of "site" has of its characters:
      | what     | values |
      | answered | Локи   |

  Scenario: The user parts the two, makes the hero the character, and lets Wikidata decide again
    When the user says the character "Q79037" of the entry "Q931597" of "wikidata" and its pair are two
    Then the entry "Q931597" of "wikidata" shows among its characters:
      | character  | shown as | parted or merged by |
      | Q79037     | none     | the user            |
      | Q135186181 | none     | the user            |
    # The hero a character of its own again: the answers stay with the one it was merged into
    And the work "same1" of "site" has of its characters:
      | what     | values             |
      | answered | Питер Паркер, Локи |
    When the user says the character "Q79037" of the entry "Q931597" of "wikidata" is the character
    Then the entry "Q931597" of "wikidata" shows among its characters:
      | character  | shown as | parted or merged by |
      | Q79037     | none     | the user            |
      | Q135186181 | Q79037   | the user            |
    # Merged into the hero, the person behind the mask has its answers moved to it
    And the work "same1" of "site" has of its characters:
      | what     | values             |
      | answered | Человек-паук, Локи |
    And the search of the characters of the work "same2" of "site" offers, here and there:
      | typed  | offered      |
      | Паркер | Человек-паук |
    When the user says the character "Q135186181" of the entry "Q931597" of "wikidata" taken back
    Then the entry "Q931597" of "wikidata" shows among its characters:
      | character  | shown as   | parted or merged by |
      | Q79037     | Q135186181 | the catalogue       |
      | Q135186181 | none       | the catalogue       |
    And the work "same1" of "site" has of its characters:
      | what     | values             |
      | answered | Питер Паркер, Локи |
