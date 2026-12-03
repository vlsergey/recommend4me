Feature: Who said a word on a pair of works
  A word on a pair said by a model the user had mark the pairs, not by the user's own hand, is kept so in the journal of
  the words on pairs and shown so, by the model's name (owner, 2026-12-03: "in the journal it is to be marked that it was
  marked not by hand but by the model"). A word the user said has no such name.

  Scenario: A word a model said is marked so in the journal, the user's own is not
    Given the site "penneda" has the work "pj1" titled "Night train" by the author "pj-ann" named "Ann Lee"
    And the site "pennedb" has the work "pj2" titled "Night train" by the author "pj-ann-l" named "Ann Lee"
    And the site "penneda" has the work "pj3" titled "Day boat" by the author "pj-bo" named "Bo Kim"
    And the site "pennedb" has the work "pj4" titled "Day boat" by the author "pj-bo-k" named "Bo Kim"
    When the model "Claude Opus 5.5" says the works "pj1" of "penneda" and "pj2" of "pennedb" of "penned" are one work
    And the user says the work "pj3" of "penneda" and the work "pj4" of "pennedb" of "penned" are one work
    Then the journal of "penned" tells the word on "pj1" of "penneda" and "pj2" of "pennedb" said by "Claude Opus 5.5"
    And the journal of "penned" tells the word on "pj3" of "penneda" and "pj4" of "pennedb" said by the user
