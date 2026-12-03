Feature: The passages of a work's own words naming its values
  As the user answers on a work's characters and pairings, the passages of its own words naming a value are quoted, as
  their mentions are counted of the index of the search: of a pairing, the paragraphs naming both its characters, both
  marked — each by the longest of its names found there. Of the content type of two sites ("penned").

  Scenario: The paragraphs naming both characters of a pairing are quoted, both marked
    Given the user adds the universe "U1" of "fake"
    And the background has run
    And the site "penneda" has the work "mq1" titled "The bridge" by the author "mq-ann" named "Ann Fox" in "en":
      """
      The Pilot and the Captain stood on the bridge.

      The Captain slept.
      """
    When the user says the work "mq1" of "penneda" is of the universe "U1" of "fake"
    And the user says the work "mq1" of "penneda" has the "characters" "fake:C1"
    And the user says the work "mq1" of "penneda" has the "characters" "fake:C2"
    Then the passages of the work "mq1" of "penneda" naming the "pairings" "pair:fake:C1|fake:C2" are, marked:
      | The Pilot and the Captain stood on the bridge.\|The Pilot\|Captain |
