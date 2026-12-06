Feature: The marks of a work's review and picture
  A site's review and picture of a work are marked +1 or -1 and taken back, the card showing the mark; a mark of
  another number is refused, of a review or a picture the work has not refused as not found.

  Scenario: A review and a picture are marked, taken back, and only with a mark of +1 or -1
    Given the site "alpha" has the work "a8" of the review "The storm scene is wonderful" and the picture of the colour "3060C0"
    When the user marks the review of the work "a8" of "alpha" as one to pick the work for
    Then the review of the work "a8" of "alpha" shows the mark 1
    When the user takes back the mark of the review of the work "a8" of "alpha"
    Then the review of the work "a8" of "alpha" shows no mark
    And marking the review "no-such" of the work "a8" of "alpha" is refused: no such review
    And marking the review "r1" of the work "a8" of "alpha" 0 is refused
    When the user marks the picture 0 of the work "a8" of "alpha" as one to pass the work by
    Then the picture of the work "a8" of "alpha" shows the mark -1
    When the user takes back the mark of the picture 0 of the work "a8" of "alpha"
    Then the picture of the work "a8" of "alpha" shows no mark
    And marking the picture 7 of the work "a8" of "alpha" is refused: no such picture
