Feature: The queue of the background works
  What runs, what waits and what is planned, and why, as the page of the background works shows the queue; and one work
  as it stands, for a screen waiting on it. What a page sent plans is planned, then done when the background runs it —
  the last runs told as done. Of the content type of two sites ("penned").

  Scenario: A work a page planned is listed planned with its reason, the works run listed done
    When the extension sends the works of "penneda":
      | work |
      | tq1  |
    Then the page of the background works shows:
      | work           | of     | state   | for   |
      | writeListIndex | penned | planned | items |
    When the background has run
    Then the page of the background works shows:
      | work           | of     | state |
      | writeListIndex | penned | done  |

  Scenario: The search learnt anew at the user's asking is planned at once, then done
    When the user has the search of "penned" learn anew
    Then the page of the background works shows:
      | work             | of     | state   | for   |
      | fitSearchWeights | penned | planned | asked |
    When the background has run
    Then the page of the background works shows:
      | work             | of     | state |
      | fitSearchWeights | penned | done  |

  Scenario: A work running is listed running, at the step and the share of it it told
    Then the page of the background works, as a work measuring the sizes of the works of "penned" runs, half done fitting "tags", shows:
      | work             | of     | state   | progress | step             |
      | measureWorkSizes | penned | running | 50 %     | fitFacet of tags |

  Scenario: The background works paused from their page set the card aside, and given it back as they go on
    When the user pauses the background works
    Then the page of the background works tells them "paused", the card "set aside"
    When the user lets the background works go on
    Then the page of the background works tells them "going on", the card "in use"

  Scenario: A paused queue begins no work planned, and stays paused when started anew; going on, it does the work
    Then a queue of its own, paused, a work planned on it, goes:
      | as                                 | the work | the queue                                     |
      | its background has run             | planned  | paused                                        |
      | it is started anew on its database | planned  | paused, a work running on it told to give way |
      | it goes on, its background run     | done     | going on                                      |

  Scenario: A tag the user ignores has the models of the fields of its type fitted anew, no work of it answered on
    Given the site "penneda" gives one work the tag "lighthouse keepers"
    When the user ignores the tag "lighthouse keepers"
    Then the page of the background works shows:
      | work           | of     | state   | for  |
      | fitFieldModels | penned | planned | tags |

  Scenario: A work of every kind a stop left is taken by its owner at the start, planned again and done
    Given a work of every kind an owner resumes left in the queue by a run before this one
    When the application starts again
    Then no work a run before this one left is in the queue, every one taken by its owner
