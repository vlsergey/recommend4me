Feature: Wikidata's names of every language
  An item of Wikidata named in the language of every language alone ("mul", "default for all languages") — "Ace
  Attorney" (Q339944), with no label in Russian or English — is named so in every language of the user that has no
  name of its own, as Wikidata shows it, and never by its bare id. Wikidata answers of the universe as it answered,
  its answer saved; of its characters it is made to say Lotta Hart's name in every language alone, where it says it in
  English.

  Background:
    Given the site answers "https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels%7Cdescriptions&ids=Q339944&languages=ru%7Cen%7Cmul" with the page saved as "catalogue-wikidata/answers/universe-of-every-language.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT DISTINCT ?part WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "FILTER NOT EXISTS { ?c wdt:P31" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "VALUES ?part {" with the answer saved as "catalogue-wikidata/answers/entries-of-every-language.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?class WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?sex WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?original WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?same WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?prop ?name ?label WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?kind ?text WHERE" with the answer saved as "catalogue-wikidata/answers/names-of-every-language.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "?p ?v WHERE { VALUES ?c" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?class ?super WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?class ?name WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"

  Scenario: A universe and a character named in every language alone are named so
    When the user adds the universe "Q339944" of "wikidata"
    Then the universe "Q339944 of wikidata" shows:
      | fact       | value        |
      | name       | Ace Attorney |
      | entry name | Ace Attorney |
    And the entry "Q339944" of "wikidata" shows among its characters:
      | name       |
      | Lotta Hart |
