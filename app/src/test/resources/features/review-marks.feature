Feature: A review marked, learnt by the model
  The user says of a review of a graded work "I would pick the work for this"; the model learns of it, and a work of a
  review alike shows the match, a work of other reviews none; the user's word on a match — "that one", "not that" — is
  kept and shown with it. The likeness is made as the reviews' vectors come — the sets of their works —, not before
  them of the marked one alone.

  Scenario: A marked review is matched in a work of a review alike, and the user's word on the match is kept
    # The marked work's review alone of the storm; the other works' each of words of its own
    Given the site "alpha" has 8 works "rm", by turns of the land graded 1 and of the sea graded 5, each of a review of its own but "rm2" of the review "The storm at sea is wonderful and terrifying, waves over the deck"
    # The catalogue the strength of a likeness is measured among: a review alike is a surprise among many
    And the site "alpha" has 30 works "rmf" more, each of a review of its own
    And the site "alpha" has the work "rmx" titled "Gale" of the tags "sea", its review "The storm at sea is wonderful and terrifying, waves over the deck again"
    And the site "alpha" has the work "rmy" titled "Barn" of the tags "land", its review "A quiet farm with fields of wheat and a sleepy barn"
    When the user marks the review of the work "rm2" of "alpha" as one to pick the work for
    And the user has the model of the grades of "books" fitted
    Then the work "rmx" of "alpha" shows its review alike the review marked of "rm2", beginning "The storm at sea"
    And the work "rmy" of "alpha" shows no review alike the review marked of "rm2"
    # The worth of every part of the input measured, and the parts weighed, of the likeness of the reviews made anew
    # fold by fold: the reviews' part among them
    When the user has the worth of every part of the input of "books" measured
    And the user has the parts of the input of "books" weighed cautiously
    Then the worth of the parts of "books" tells what the likeness of the reviews marked is worth
    And the weighing of the parts of "books" is shown
    When the user says the review of the work "rmx" of "alpha" is alike the review marked of "rm2"
    And the background has run
    Then the work "rmx" of "alpha" shows its review alike the review marked of "rm2", said so
    When the user says the review of the work "rmx" of "alpha" is unlike the review marked of "rm2"
    And the background has run
    Then the work "rmx" of "alpha" no longer offers its review as alike the review marked of "rm2"
    And the user takes back the mark of the review of the work "rm2" of "alpha"
    And the user takes back the grades of the works "rm1, rm2, rm3, rm4, rm5, rm6, rm7, rm8" of "alpha"
