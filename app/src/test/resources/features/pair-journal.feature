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
    When the user says of the pairs of works of "penned":
      | first          | second         | word | said by         |
      | pj1 of penneda | pj2 of pennedb | SAME | Claude Opus 5.5 |
      | pj3 of penneda | pj4 of pennedb | SAME | the user        |
    Then the journal of "penned" shows of the works "pj1 of penneda" and "pj2 of pennedb":
      | word | said by         |
      | SAME | Claude Opus 5.5 |
    And the journal of "penned" shows of the works "pj3 of penneda" and "pj4 of pennedb":
      | word | said by  |
      | SAME | the user |

  Scenario: Of two words on a pair said at one instant, the one said last is the newest
    Two works the user said to be of one series and then a translation: the series is taken apart and the word
    "translation" said at the same instant, two words of the journal; the one said last alone is the newest, and can be
    undone. ("Different" is refused on two works of one series: the user takes the series back first.)
    Given the site "penneda" has the works:
      | work | title     | authors      |
      | pj5  | Long road | pj-cy:Cy Doe |
    And the site "pennedb" has the works:
      | work | title          | authors        |
      | pj6  | Long road back | pj-cy-d:Cy Doe |
    When the user says of the pairs of works of "penned":
      | first          | second         | word      |
      | pj5 of penneda | pj6 of pennedb | SERIES      |
      | pj5 of penneda | pj6 of pennedb | TRANSLATION |
    Then the journal of "penned" shows of the works "pj5 of penneda" and "pj6 of pennedb":
      | word        | before | to undo | at once with the next |
      | TRANSLATION | none   | yes     | yes                   |
      | none        | SERIES | no      | no                    |
