@ci
Feature: The queue of the background works
  What runs, what waits and what is planned, and why, as the page of the background works shows the queue; and one work
  as it stands, for a screen waiting on it. What a page sent plans is planned, then done when the background runs it —
  the last runs told as done. Of the content type of two sites ("penned").

  Scenario: A work a page planned is listed planned with its reason, the works run listed done
    When the extension sends the works of "penneda":
      | work |
      | tq1  |
    Then the page of the background works shows:
      | work           | of     | site    | state   | for   | priority   |
      | writeListIndex | penned | penneda | planned | items | background |
    When the background has run
    Then the page of the background works shows:
      | work           | of     | site    | state |
      | writeListIndex | penned | penneda | done  |
    And the graph of the background works tells "writeListIndex" of "penned" of "penneda" done, with how long it worked

  Scenario: The search learnt anew at the user's asking is planned at once, then done
    When the user has the search of "penned" learn anew
    Then the page of the background works shows:
      | work             | of     | state   | for   | priority |
      | fitSearchWeights | penned | planned | asked | asked    |
    When the background has run
    Then the page of the background works shows:
      | work             | of     | state |
      | fitSearchWeights | penned | done  |

  Scenario: A work running is listed running, at the step and the share of it it told
    Given the fields of the site "penneda" are learnt by "counting"
    And the site "penneda" has the works:
      | work | tags |
      | tq2  | land |
    When the user answers on the works of "penneda":
      | work | field | value | answer |
      | tq2  | tags  | land  | yes    |
    Then the page of the background works, asked as the models of the fields of "penneda" are fitted, shows:
      | work           | of     | state   | progress | step                          |
      | fitFieldModels | penned | running | told     | fitFacet of standard:facet.tags |

  Scenario: The background works paused from their page set the card aside, and given it back as they go on
    When the user pauses the background works
    Then the page of the background works tells them "paused", the card "set aside"
    When the user lets the background works go on
    Then the page of the background works tells them "going on", the card "in use"

  Scenario: Paused, a work running gives way and none begins, a start too; going on, the work is done
    Given the site "penneda" has the works:
      | work |
      | tq3  |
    When the user pauses the background works as the chapters of the work "tq3" of "penneda" are encoded
    Then the page of the background works lists:
      | work                   | of     | state   | priority   |
      | encodeSiteItemChapters | penned | planned | background |
    When the background has run
    And the application starts again
    Then the page of the background works tells them "paused", the card "set aside"
    And the page of the background works lists:
      | work                   | of     | state   | priority   |
      | encodeSiteItemChapters | penned | planned | background |
    When the user lets the background works go on
    And the background has run
    Then the page of the background works lists no work "encodeSiteItemChapters" of "penned" to be done
    And the page of the background works tells them "going on", the card "in use"

  Scenario: A tag the user ignores has the models of the fields of its type fitted anew, no work of it answered on
    Given the site "penneda" gives one work the tag "lighthouse keepers"
    When the user ignores the tag "lighthouse keepers"
    Then the page of the background works shows:
      | work           | of     | state   | for  |
      | fitFieldModels | penned | planned | tags |

  Scenario: A work of every kind a stop left is taken by its owner at the start, planned again and done
    Given a work of every kind an owner resumes left in the queue by a run before this one
    When the application starts again, the background not run yet
    Then the page of the background works lists a work of every kind the run before this one left, to be done
    When the background has run
    Then the page of the background works lists none of the kinds the run before this one left to be done

  Scenario: A run of a work over the works tells whether it went to the end of its works
    Given the site "penneda" has the works:
      | work |
      | tq5  |
    When the user grades the work "tq5" of "penneda" 5
    Then the page of the background works lists:
      | work               | of     | state   | for   | priority   |
      | relistChangedWorks | penned | planned | grade | background |
      | fitGradeModels     | penned | planned | grade | background |
    When the background has run
    Then the page of the background works lists:
      | work         | of     | state | to      |
      | predictWorks | penned | done  | the end |
