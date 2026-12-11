@ci
Feature: A review marked, learnt by the model
  The user says of a review of a graded work "I would pick the work for this"; the model learns of it, and a work of a
  review alike shows the match, a work of other reviews none; the user's word on a match — "that one", "not that" — is
  kept and shown with it. The likeness is made as the reviews' vectors come — the sets of their works —, not before
  them of the marked one alone.

  Scenario: A marked review is matched in a work of a review alike, and the user's word on the match is kept
    # The marked work's review alone of the storm; the other works' each of words of its own
    Given the site "alpha" has the works:
      | work | title    | tags | annotation | review                                                            |
      | rm1  | Voyage 1 | land | A tale     | bridge jungle ribbon                                              |
      | rm2  | Voyage 2 | sea  | A tale     | The storm at sea is wonderful and terrifying, waves over the deck |
      | rm3  | Voyage 3 | land | A tale     | desert ladder tunnel                                              |
      | rm4  | Voyage 4 | sea  | A tale     | engine mirror valley                                              |
      | rm5  | Voyage 5 | land | A tale     | forest needle window                                              |
      | rm6  | Voyage 6 | sea  | A tale     | garden orchard yarrow                                             |
      | rm7  | Voyage 7 | land | A tale     | hammer pencil zipper                                              |
      | rm8  | Voyage 8 | sea  | A tale     | island quarry anchor                                              |
    And the user grades the works of "alpha":
      | work               | grade |
      | rm1, rm3, rm5, rm7 | 1     |
      | rm2, rm4, rm6, rm8 | 5     |
    # The catalogue the strength of a likeness is measured among: a review alike is a surprise among many
    And the site "alpha" has 6 works of each of:
      | work  | title    | tags | annotation | review         |
      | rmfa# | Other a# | land | A tale     | apple other #  |
      | rmfb# | Other b# | land | A tale     | basket other # |
      | rmfc# | Other c# | land | A tale     | cobble other # |
      | rmfd# | Other d# | land | A tale     | kettle other # |
      | rmfe# | Other e# | land | A tale     | saddle other # |
    And the site "alpha" has the works:
      | work | title | tags | annotation | review                                                                  |
      | rmx  | Gale  | sea  | A tale     | The storm at sea is wonderful and terrifying, waves over the deck again |
      | rmy  | Barn  | land | A tale     | A quiet farm with fields of wheat and a sleepy barn                     |
    When the user marks the review of the work "rm2" of "alpha" as one to pick the work for
    And the user has the model of the grades of "books" fitted
    Then the work "rmx" of "alpha" shows its reviews alike those marked of "rm2":
      | beginning        | said    |
      | The storm at sea | nothing |
    And the work "rmy" of "alpha" shows its reviews alike those marked of "rm2":
      | beginning | said |
    # The worth of every part of the input measured, and the parts weighed, of the likeness of the reviews made anew
    # fold by fold: the reviews' part among them
    When the user has the worth of every part of the input of "books" measured
    And the user presses on the page of the models of "books":
      | press           | value      |
      | weigh the parts | cautiously |
    And the background has run
    Then the page of the models of "books" shows:
      | parts' worth measured, among others | standard:model.reviews |
      | parts weighed                       | yes                    |
    When the user says the review of the work "rmx" of "alpha" is alike the one marked of "rm2"
    And the background has run
    Then the work "rmx" of "alpha" shows its reviews alike those marked of "rm2":
      | beginning        | said  |
      | The storm at sea | alike |
    When the user says the review of the work "rmx" of "alpha" is unlike the one marked of "rm2"
    And the background has run
    Then the work "rmx" of "alpha" shows its reviews alike those marked of "rm2":
      | beginning | said |
    And the user takes back the mark of the review of the work "rm2" of "alpha"
    And the user grades the works of "alpha":
      | work                                   | grade      |
      | rm1, rm2, rm3, rm4, rm5, rm6, rm7, rm8 | taken back |
