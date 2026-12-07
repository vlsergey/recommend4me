Feature: Wikidata, the catalogue of the universes
  A universe is found in Wikidata by its name — by its names and aliases in every language of the user, then by the
  whole text of its items —, and added with its characters as Wikidata says them: whatever is in it or in any part of
  it, each with its names in the user's languages, its classes and its sex; a version of another character, based on
  it and going by its name, is no character of its own. Wikidata answers as it answered of the universe of "Omamori
  Himari", its answers saved — but one: what its characters are based on, of which it says nothing, made to say that
  Tamamo-no-Mae of the manga is based on the heroine of the legend (Q1327792), an item outside the universe.

  Background:
    Given the site answers "https://www.wikidata.org/w/api.php?action=wbsearchentities&format=json&type=item&limit=10&language=ru&uselang=ru&search=Omamori%20Himari" with the page saved as "catalogue-wikidata/answers/search-ru.json"
    And the site answers "https://www.wikidata.org/w/api.php?action=wbsearchentities&format=json&type=item&limit=10&language=en&uselang=en&search=Omamori%20Himari" with the page saved as "catalogue-wikidata/answers/search-en.json"
    And the site answers "https://www.wikidata.org/w/api.php?action=query&format=json&list=search&srnamespace=0&srlimit=10&srsearch=Omamori%20Himari" with the page saved as "catalogue-wikidata/answers/text-search.json"
    And the site answers "https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels%7Cdescriptions&ids=Q1203079%7CQ104531215%7CQ141663400%7CQ21002391%7CQ142364247%7CQ141660259%7CQ141660263%7CQ142364273%7CQ141660257%7CQ141660264&languages=ru%7Cen" with the page saved as "catalogue-wikidata/answers/found.json"
    And the site answers "https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels%7Cdescriptions&ids=Q141663400&languages=ru%7Cen" with the page saved as "catalogue-wikidata/answers/universe.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "FILTER NOT EXISTS { ?c wdt:P31" with the answer saved as "catalogue-wikidata/answers/universe-statements.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT DISTINCT ?part WHERE" with the answer saved as "catalogue-wikidata/answers/parts.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "VALUES ?part {" with the answer saved as "catalogue-wikidata/answers/entries.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?class WHERE" with the answer saved as "catalogue-wikidata/answers/classes-of-entries.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?sex WHERE" with the answer saved as "catalogue-wikidata/answers/sexes.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?original WHERE" with the answer saved as "catalogue-wikidata/answers/based-on-legend.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?kind ?text WHERE" with the answer saved as "catalogue-wikidata/answers/names.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "?p ?v WHERE { VALUES ?c" with the answer saved as "catalogue-wikidata/answers/statements.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?class ?super WHERE" with the answer saved as "catalogue-wikidata/answers/classes-above.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?class ?name WHERE" with the answer saved as "catalogue-wikidata/answers/class-names.json"

  Scenario: A universe found in Wikidata is added with its characters
    Then looking for the universes named "Omamori Himari" finds, among others:
      | catalogue | entry      | name                       |
      | wikidata  | Q141663400 | вселенная «Омамори Химари» |
    When the user adds the universe "Q141663400" of "wikidata"
    # Tamamo-no-Mae, based on an item outside the universe, is no version of another character of it
    Then the entry "Q141663400" of "wikidata" shows among its characters:
      | name          |
      | Ринко Кудзаки |
      | Тамамо но Маэ |
    And the universe "Q141663400 of wikidata" shows:
      | fact                                         | value |
      | listed of an entry, with no fandom of penneda | yes   |
      | listed of a fandom of penneda                 | no    |
    When the user turns the characters of the universe "Q141663400 of wikidata" off
    And the user asks for the universe "Q141663400 of wikidata" anew
    Then the entry "Q141663400" of "wikidata" shows among its characters:
      | name          |
      | Ринко Кудзаки |
    And the universe "u:999999" shows:
      | fact   | value |
      | listed | no    |

  Scenario: Wikidata busy at a request, it is asked again, and the universe is found all the same
    Given the site is busy at the first request of "https://www.wikidata.org/w/api.php?action=wbsearchentities&format=json&type=item&limit=10&language=ru&uselang=ru&search=Omamori%20Himari"
    Then looking for the universes named "Omamori Himari" finds, among others:
      | catalogue | entry      | name                       |
      | wikidata  | Q141663400 | вселенная «Омамори Химари» |

  Scenario: A universe Wikidata did not answer of as it was asked anew at a start is asked again a day later, not at every start
    Given the user adds the universe "Q141663400" of "wikidata"
    And the universe "Q141663400 of wikidata" was kept before the languages it was asked in were kept
    And the site does not answer the first request of "https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels%7Cdescriptions&ids=Q141663400&languages=ru%7Cen"
    When the application starts again
    And the background has run
    Then the universe "Q141663400 of wikidata" shows:
      | fact       | value                       |
      | entry read | no, the catalogue was silent |
    When the application starts again
    And the background has run
    Then the universe "Q141663400 of wikidata" shows:
      | fact       | value                       |
      | entry read | no, the catalogue was silent |
    When 2 days pass since the catalogue was silent of the universe "Q141663400 of wikidata"
    And the application starts again
    And the background has run
    Then the universe "Q141663400 of wikidata" shows:
      | fact           | value  |
      | entry read     | yes    |
      | entry asked in | ru, en |

  Scenario: Wikidata not answering of a universe, it is not added and the user is told the catalogue is silent
    Then adding the universe "Q1" of "wikidata" is refused: the catalogue is silent

  Scenario: A universe kept before the languages it was asked in were kept is asked of Wikidata anew as the application starts
    Given the user adds the universe "Q141663400" of "wikidata"
    And the universe "Q141663400 of wikidata" was kept before the languages it was asked in were kept
    When the application starts again
    And the background has run
    Then the universe "Q141663400 of wikidata" shows:
      | fact           | value  |
      | entry asked in | ru, en |
