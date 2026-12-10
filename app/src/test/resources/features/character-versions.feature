Feature: A version of a character is that character, merged into its original unless the user says they are two
  A character of a film or a series is often an item of Wikidata of its own, based on (P144) the character of the
  original work: Gwen Stacy of the films of Gwen Stacy of the comics, Peter Maximoff of the X-Men films of Quicksilver.
  The universe's screen shows a version beside its original wherever the two are characters of one universe of the
  dictionary - of one entry of Wikidata, or of two entries the universe is bound to. A version is the same character
  adapted - of a film, a series, an animation or a game, its own name a name of the original - and of one original,
  never of a version: "based on" alone made Superman, Captain America and Bizarro one character (2026-12-10). A version
  is merged into its original by Wikidata's word, both characters kept (owner, 2026-12-10): the answers given on the
  version stay its own and count as the original's; the user may say they are two - the version a character of its
  own again, exactly as it was - or one, or take the word back. Wikidata answers as it would of the Marvel multiverse
  and of the Marvel Cinematic Universe, trimmed to these characters, with two characters of no item of Wikidata: a
  game's Gwen Stacy based on the films' one, and a comics' Gwen Stacy of another world based on the original.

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
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?text WHERE" with the answer saved as "catalogue-wikidata/answers/versions/original-names.json"
    # What is left of either universe's queries is of the names of its entries
    And the site answers the query to "https://query.wikidata.org/sparql" holding "VALUES ?c { wd:Q945817 " with the answer saved as "catalogue-wikidata/answers/versions/marvel-names.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "VALUES ?c { wd:Q105697028 }" with the answer saved as "catalogue-wikidata/answers/versions/films-names.json"
    And the user adds the universe "Q598824" of "wikidata"
    And the user adds the universe "Q642878" of "wikidata"

  Scenario: A version is merged into its original of the same universe, of its entry or of another the universe is bound to, by Wikidata's word
    Given the extension sends the works of "site":
      | work      | title                 |
      | versions1 | The fastest man alive |
    And the user answers on the works "versions1" of "site":
      | field      | value               | answer |
      | universe   | Q642878 of wikidata | yes    |
      | characters | wikidata:Q105697028 | yes    |
    # The films' Gwen Stacy is a version of the comics' Gwen Stacy, of one entry: one character. Michelle Jones of the
    # films, based on Mary Jane Watson, goes by a name of her own ("MJ" is a name of both); Amalgam's Super-Soldier is
    # based on Captain America and Superman; the game's Gwen Stacy is based on a version; the other world's Gwen Stacy
    # is a comics character of her own: each a character of its own
    Then the entry "Q598824" of "wikidata" shows among its characters:
      | character  | shown as | original | version parted or merged by | merged into |
      | Q98454800  | Q945817  | Q945817  | the catalogue               | Гвен Стейси |
      | Q945817    | none     | none     | none                        | none        |
      | Q23894605  | none     | none     | none                        | none        |
      | Q27810     | none     | none     | none                        | none        |
      | Q3977627   | none     | none     | none                        | none        |
      | Q190679    | none     | none     | none                        | none        |
      | Q900000001 | none     | none     | none                        | none        |
      | Q900000002 | none     | none     | none                        | none        |
    # Peter Maximoff of the films and Quicksilver are of two universes of the dictionary: nothing to merge
    And the entry "Q642878" of "wikidata" shows among its characters:
      | character  | shown as | original | merged into |
      | Q105697028 | none     | none     | none        |
    When the user binds the universe "Q598824 of wikidata" to the entry "Q642878" of "wikidata"
    Then the entry "Q642878" of "wikidata" shows among its characters:
      | character  | shown as | original | version parted or merged by | merged into |
      | Q105697028 | Q929273  | Q929273  | the catalogue               | Ртуть       |
    # The answer given on the version counts as its original's
    And the work "versions1" of "site" has of its characters:
      | what                   | values          |
      | answered               | Ртуть           |
      | merged into it of Ртуть | Питер Максимофф |
    # Bound no more, the version is a character of its own again, its answer its own
    When the user takes the universe "Q598824 of wikidata" off the entry "Q642878" of "wikidata"
    Then the entry "Q642878" of "wikidata" shows among its characters:
      | character  | shown as | original | merged into |
      | Q105697028 | none     | none     | none        |
    And the work "versions1" of "site" has of its characters:
      | what     | values          |
      | answered | Питер Максимофф |

  Scenario: The user says a version and its original are two, one, and takes the word back
    Given the extension sends the works of "site":
      | work      | title               |
      | versions2 | Days of future past |
    And the user binds the universe "Q598824 of wikidata" to the entry "Q642878" of "wikidata"
    And the user answers on the works "versions2" of "site":
      | field      | value               | answer |
      | universe   | Q642878 of wikidata | yes    |
      | characters | wikidata:Q105697028 | yes    |
    Then the work "versions2" of "site" has of its characters:
      | what     | values |
      | answered | Ртуть  |
    # Two: the version a character of its own again, exactly as it was
    When the user says the version "Q105697028" of the entry "Q642878" of "wikidata" and its original are two
    Then the entry "Q642878" of "wikidata" shows among its characters:
      | character  | shown as | original | version parted or merged by | merged into |
      | Q105697028 | none     | Q929273  | the user                    | none        |
    And the work "versions2" of "site" has of its characters:
      | what     | values          |
      | answered | Питер Максимофф |
    When the user says the version "Q105697028" of the entry "Q642878" of "wikidata" is one with its original
    Then the entry "Q642878" of "wikidata" shows among its characters:
      | character  | shown as | original | version parted or merged by | merged into |
      | Q105697028 | Q929273  | Q929273  | the user                    | Ртуть       |
    And the work "versions2" of "site" has of its characters:
      | what     | values |
      | answered | Ртуть  |
    # The word taken back, Wikidata's word merges them
    When the user says the version "Q105697028" of the entry "Q642878" of "wikidata" taken back
    Then the entry "Q642878" of "wikidata" shows among its characters:
      | character  | shown as | original | version parted or merged by | merged into |
      | Q105697028 | Q929273  | Q929273  | the catalogue               | Ртуть       |
    # Parted by the relation, from the chip's menu, the user's word is that they are two
    When the user parts the character "wikidata:Q105697028" from the one it is merged into
    Then the entry "Q642878" of "wikidata" shows among its characters:
      | character  | shown as | original | version parted or merged by | merged into |
      | Q105697028 | none     | Q929273  | the user                    | none        |
    And the work "versions2" of "site" has of its characters:
      | what     | values          |
      | answered | Питер Максимофф |
    # Merged into its original by the relation, the user's word is that they are one
    When the user merges the character "wikidata:Q105697028" into "wikidata:Q929273"
    Then the entry "Q642878" of "wikidata" shows among its characters:
      | character  | shown as | original | version parted or merged by | merged into |
      | Q105697028 | Q929273  | Q929273  | the user                    | Ртуть       |
    And the user says the version "Q105697028" of the entry "Q642878" of "wikidata" taken back
    And the user takes the universe "Q598824 of wikidata" off the entry "Q642878" of "wikidata"
