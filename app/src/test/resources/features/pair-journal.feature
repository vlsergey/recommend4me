Feature: Who said a word on a pair of works
  A word on a pair said by a model the user had mark the pairs, not by the user's own hand, is kept so in the journal of
  the words on pairs and shown so, by the model's name (owner, 2026-12-03: "in the journal it is to be marked that it was
  marked not by hand but by the model"). A word the user said has no such name.

  Scenario: A word a model said is marked so in the journal, the user's own is not
    Given the site "penneda" has the works:
      | work | title       | authors        |
      | pj1  | Night train | pj-ann:Ann Lee |
    And the site "pennedb" has the works:
      | work | title       | authors          |
      | pj2  | Night train | pj-ann-l:Ann Lee |
    And the site "penneda" has the works:
      | work | title    | authors      |
      | pj3  | Day boat | pj-bo:Bo Kim |
    And the site "pennedb" has the works:
      | work | title    | authors        |
      | pj4  | Day boat | pj-bo-k:Bo Kim |
    When the model "Claude Opus 5.5" says the works "pj1" of "penneda" and "pj2" of "pennedb" of "penned" are one work
    And the user says the work "pj3" of "penneda" and the work "pj4" of "pennedb" of "penned" are one work
    Then the journal of "penned" tells the word on "pj1" of "penneda" and "pj2" of "pennedb" said by "Claude Opus 5.5"
    And the journal of "penned" tells the word on "pj3" of "penneda" and "pj4" of "pennedb" said by the user

  Scenario: Of two words on a pair said at one instant, the one said last is the newest
    Two works the user said to be of one series and then different: the series is taken apart and the word "different"
    said at the same instant, two words of the journal; the one said last alone is the newest, and can be undone.
    Given the site "penneda" has the works:
      | work | title     | authors      |
      | pj5  | Long road | pj-cy:Cy Doe |
    And the site "pennedb" has the works:
      | work | title          | authors        |
      | pj6  | Long road back | pj-cy-d:Cy Doe |
    When the user says the work "pj5" of "penneda" and the work "pj6" of "pennedb" of "penned" are of one series
    And the user says the work "pj5" of "penneda" and the work "pj6" of "pennedb" of "penned" are different
    Then the journal of "penned" lets the word "DIFFERENT" on "pj5" of "penneda" and "pj6" of "pennedb" be undone, not the series taken apart with it
