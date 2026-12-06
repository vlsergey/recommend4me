Feature: The queue of the background works
  What runs, what waits and what is planned, and why, as the page of the models shows the queue; and one work as it
  stands, for a screen waiting on it. What a page sent plans is planned, then done when the background runs it — the
  last runs told as done. Of the content type of two sites ("penned").

  Scenario: A work a page planned is listed planned with its reason, the works run listed done
    When the extension sends the works of "penneda":
      | work |
      | tq1  |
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

  Scenario: The background works paused from their page set the card aside, and given it back as they go on
    When the user pauses the background works, then lets them go on
    Then the queue was told paused, the card set aside; then going on, the card given back

  Scenario: A paused queue begins no work planned, and stays paused when started anew; going on, it does the work
    Given a queue of its own, paused
    When a work is planned on it and its background has run
    Then the work stays planned, not run
    And a queue started anew on its database is paused, a work running on it told to give way as it is paused
    When it goes on and its background has run
    Then the work is done

  Scenario: A tag the user ignores has the models of the fields of its type fitted anew, no work of it answered on
    Given the site "penneda" gives one work the tag "lighthouse keepers"
    When the user ignores the tag "lighthouse keepers"
    Then the work "FIT_FIELD_MODELS" of "penned" is told as planned, for "tags"

  Scenario: A work of every kind a stop left is taken by its owner at the start, planned again and done
    Given a work of every kind an owner resumes left in the queue by a run before this one
    When the start takes the works the last run left
    Then every one is taken by its owner, none left of a run before, and done as the background runs
