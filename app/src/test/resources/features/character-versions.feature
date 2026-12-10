Feature: A version of a character is that character
  A character of a film or a series is often an item of Wikidata of its own, based on (P144) the character of the
  original work: Gwen Stacy of the films of Gwen Stacy of the comics, Peter Maximoff of the X-Men films of Quicksilver.
  For the user they are one character (owner, 2026-12-10): a version is merged into its original wherever the two are
  characters of one universe of the dictionary — of one entry of Wikidata, or of two entries the universe is bound to —,
  many versions into one original, the answers on the works given on the version counted as the original's. The user
  parts a version from its original on the universe's screen, or lets Wikidata decide again. Wikidata answers as it
  would of the Marvel multiverse and of the Marvel Cinematic Universe, trimmed to these characters.

  Background:
    Given the site answers "https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels%7Cdescriptions&ids=Q598824&languages=ru%7Cen%7Cmul" with the page saved as "catalogue-wikidata/answers/versions/Q598824.json"
    And the site answers "https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels%7Cdescriptions&ids=Q642878&languages=ru%7Cen%7Cmul" with the page saved as "catalogue-wikidata/answers/versions/Q642878.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "|wdt:P1434)* wd:Q598824 ." with the answer saved as "catalogue-wikidata/answers/versions/marvel-parts.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "|wdt:P1434)* wd:Q642878 ." with the answer saved as "catalogue-wikidata/answers/versions/films-parts.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "ps:P463 wd:Q598824" with the answer saved as "catalogue-wikidata/answers/versions/marvel-entries.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "ps:P463 wd:Q642878" with the answer saved as "catalogue-wikidata/answers/versions/films-entries.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?p ?v WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?class WHERE" with the answer saved as "catalogue-wikidata/answers/versions/classes.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?class ?super WHERE" with the answer saved as "catalogue-wikidata/answers/classes-above.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?class ?name WHERE" with the answer saved as "catalogue-wikidata/answers/class-names.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?sex WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?original WHERE" with the answer saved as "catalogue-wikidata/answers/versions/based-on.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?same WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?prop ?name ?label WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    # What is left of either universe's queries is of the names of its entries
    And the site answers the query to "https://query.wikidata.org/sparql" holding "VALUES ?c { wd:Q945817 " with the answer saved as "catalogue-wikidata/answers/versions/marvel-names.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "VALUES ?c { wd:Q105697028 }" with the answer saved as "catalogue-wikidata/answers/versions/films-names.json"
    And the user adds the universe "Q598824" of "wikidata"
    And the user adds the universe "Q642878" of "wikidata"

  Scenario: A version is merged into its original of the same universe, of its entry or of another the universe is bound to
    Given the extension sends the works of "site":
      | work      | title                 |
      | versions1 | The fastest man alive |
    And the user answers on the works "versions1" of "site":
      | field      | value               | answer |
      | universe   | Q642878 of wikidata | yes    |
      | characters | wikidata:Q105697028 | yes    |
    # The films' Gwen Stacy is the comics' Gwen Stacy, of one entry
    Then the entry "Q598824" of "wikidata" shows among its characters:
      | character | shown as | original | version parted or merged by |
      | Q98454800 | Q945817  | Q945817  | the catalogue               |
      | Q945817   | none     | none     | none                        |
    # Peter Maximoff of the films and Quicksilver are of two universes of the dictionary: two characters
    And the entry "Q642878" of "wikidata" shows among its characters:
      | character  | shown as | original |
      | Q105697028 | none     | none     |
    And the work "versions1" of "site" has of its characters:
      | what     | values          |
      | answered | Питер Максимофф |
    When the user binds the universe "Q598824 of wikidata" to the entry "Q642878" of "wikidata"
    Then the entry "Q642878" of "wikidata" shows among its characters:
      | character  | shown as | original | version parted or merged by |
      | Q105697028 | Q929273  | Q929273  | the catalogue               |
    # The answer given on the version counts as its original's
    And the work "versions1" of "site" has of its characters:
      | what     | values |
      | answered | Ртуть  |
    # Bound no more, they are two again: the answer stays with the original
    When the user takes the universe "Q598824 of wikidata" off the entry "Q642878" of "wikidata"
    Then the entry "Q642878" of "wikidata" shows among its characters:
      | character  | shown as | original |
      | Q105697028 | none     | none     |
    And the work "versions1" of "site" has of its characters:
      | what     | values |
      | answered | Ртуть  |

  Scenario: The user parts a version from its original, makes them one, and lets Wikidata decide again
    Given the extension sends the works of "site":
      | work      | title               |
      | versions2 | Days of future past |
    And the user binds the universe "Q598824 of wikidata" to the entry "Q642878" of "wikidata"
    And the user answers on the works "versions2" of "site":
      | field      | value               | answer |
      | universe   | Q642878 of wikidata | yes    |
      | characters | wikidata:Q105697028 | yes    |
    When the user says the version "Q105697028" of the entry "Q642878" of "wikidata" and its original are two
    Then the entry "Q642878" of "wikidata" shows among its characters:
      | character  | shown as | original | version parted or merged by |
      | Q105697028 | none     | Q929273  | the user                    |
    # The version a character of its own again: the answer stays with the original it was merged into
    And the work "versions2" of "site" has of its characters:
      | what     | values |
      | answered | Ртуть  |
    When the user says the version "Q105697028" of the entry "Q642878" of "wikidata" is one with its original
    Then the entry "Q642878" of "wikidata" shows among its characters:
      | character  | shown as | original | version parted or merged by |
      | Q105697028 | Q929273  | Q929273  | the user                    |
    When the user says the version "Q105697028" of the entry "Q642878" of "wikidata" taken back
    Then the entry "Q642878" of "wikidata" shows among its characters:
      | character  | shown as | original | version parted or merged by |
      | Q105697028 | Q929273  | Q929273  | the catalogue               |
    And the user takes the universe "Q598824 of wikidata" off the entry "Q642878" of "wikidata"
