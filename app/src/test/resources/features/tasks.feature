Feature: The queue of the background works
  What runs, what waits and what is planned, and why, as the page of the models shows the queue; and one work as it
  stands, for a screen waiting on it. What a page sent plans is planned, then done when the background runs it — the
  last runs told as done. Of the content type of two sites ("penned").

  Scenario: A work a page planned is listed planned with its reason, the works run listed done
    When the extension sends a page of the work "tq1" of "penneda"
    Then the queue lists a work planned, with the reason it was planned for
    And that work is told as planned
    When the background has run
    Then the queue lists the works done, the last one told as done

  Scenario: The search learnt anew at the user's asking is planned at once, then done
    When the user has the search of "penned" learn anew
    Then the work "FIT_SEARCH_WEIGHTS" of "penned" is told as planned
    When the background has run
    Then the work "FIT_SEARCH_WEIGHTS" of "penned" is told as done

  Scenario: A work running is listed running, at the step and the share of it it told
    When the queue is listed as a work of "penned" runs, half done fitting "tags"
    Then the queue listed the work running, half done, at fitting "tags"

  Scenario: A tag the user ignores has the models of the fields of its type fitted anew, no work of it answered on
    Given the site "penneda" gives one work the tag "lighthouse keepers"
    When the user ignores the tag "lighthouse keepers"
    Then the work "FIT_FIELD_MODELS" of "penned" is told as planned, for "tags"
