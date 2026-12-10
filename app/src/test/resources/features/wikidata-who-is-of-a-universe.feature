Feature: Who is of a universe of Wikidata
  The characters of a universe are whatever says itself it is in it or in a part of it, and whatever its parts list
  among their characters (P674) — but a guest: one a part lists that says itself it is of other works alone. A
  crossover is a part of both universes it joins, and lists the characters of both: Jean Grey, listed by the comics
  "Star Trek/X-Men" and said to be of Marvel's works alone, is no character of Star Trek (owner, 2026-12-10). The
  members of a band (P463 "member of" the band, the former too) are its characters, a person as much a character as a
  fictional one: the fans write of the real people of the band (owner, 2026-12-10). Wikidata answers as it answered of
  the universe of Star Trek — its parts and characters trimmed to the crossover, Spock and Jean Grey — and of Tokio
  Hotel, its answers saved.

  Scenario: A character of another franchise a crossover lists is no character of the universe
    Given the site answers "https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels%7Cdescriptions&ids=Q18043309&languages=ru%7Cen%7Cmul" with the page saved as "catalogue-wikidata/answers/guests/star-trek.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "|wdt:P1434)* wd:Q18043309 ." with the answer saved as "catalogue-wikidata/answers/guests/star-trek-parts.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "ps:P463 wd:Q18043309" with the answer saved as "catalogue-wikidata/answers/guests/star-trek-entries.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?home WHERE { VALUES ?c { wd:Q5350072 }" with the answer saved as "catalogue-wikidata/answers/guests/star-trek-homes.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?class WHERE { VALUES ?c { wd:Q16341 }" with the answer saved as "catalogue-wikidata/answers/guests/star-trek-classes.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?class ?super WHERE" with the answer saved as "catalogue-wikidata/answers/guests/star-trek-classes-above.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?class ?name WHERE" with the answer saved as "catalogue-wikidata/answers/guests/star-trek-class-names.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?kind ?text WHERE" with the answer saved as "catalogue-wikidata/answers/guests/star-trek-names.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?sex WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?original WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?same WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?prop ?name ?label WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?p ?v WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    When the user adds the universe "Q18043309" of "wikidata"
    # Spock, listed by the crossover too, says himself he is of Star Trek
    Then the entry "Q18043309" of "wikidata" shows its characters:
      | character | name | kept |
      | Q16341    | Спок | yes  |

  Scenario: The members of a band are its characters
    Given the site answers "https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels%7Cdescriptions&ids=Q386216&languages=ru%7Cen%7Cmul" with the page saved as "catalogue-wikidata/answers/band/tokio-hotel.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "|wdt:P1434)* wd:Q386216 ." with the answer saved as "catalogue-wikidata/answers/band/tokio-hotel-parts.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "ps:P463 wd:Q386216" with the answer saved as "catalogue-wikidata/answers/band/tokio-hotel-members.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?class WHERE" with the answer saved as "catalogue-wikidata/answers/band/tokio-hotel-classes.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?class ?super WHERE" with the answer saved as "catalogue-wikidata/answers/band/tokio-hotel-classes-above.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?class ?name WHERE" with the answer saved as "catalogue-wikidata/answers/band/tokio-hotel-class-names.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?kind ?text WHERE" with the answer saved as "catalogue-wikidata/answers/band/tokio-hotel-names.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?sex WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?original WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?same WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?prop ?name ?label WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "SELECT ?c ?p ?v WHERE" with the answer saved as "catalogue-wikidata/answers/nothing.json"
    When the user adds the universe "Q386216" of "wikidata"
    Then the entry "Q386216" of "wikidata" shows among its characters:
      | character | name          | classes | kept |
      | Q155041   | Билл Каулитц  | Q5      | yes  |
      | Q1622098  | Том Каулитц   | Q5      | yes  |
      | Q2079788  | Георг Листинг | Q5      | yes  |
      | Q1815445  | Густав Шефер  | Q5      | yes  |

  Scenario: The query service past its minute is told as a timeout, not as an answer the catalogue could not read
    # The query service answers 200 and the rows it found so far, then its own stack of the timeout (shortened here)
    Given the site answers "https://www.wikidata.org/w/api.php?action=wbgetentities&format=json&props=labels%7Cdescriptions&ids=Q18043309&languages=ru%7Cen%7Cmul" with the page saved as "catalogue-wikidata/answers/guests/star-trek.json"
    And the site answers the query to "https://query.wikidata.org/sparql" holding "|wdt:P1434)* wd:Q18043309 ." with the answer saved as "catalogue-wikidata/answers/guests/star-trek-timeout.json"
    Then adding the universe "Q18043309" of "wikidata" is refused: the catalogue is silent, telling "java.lang.Thread.run(Thread.java:750)"
