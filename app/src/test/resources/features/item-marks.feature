Feature: The marks of a work's review and picture
  A site's review and picture of a work are marked +1 or -1 and taken back, the card showing the mark; a mark of
  another number is refused, of a review or a picture the work has not refused as not found.

  Scenario: A review and a picture are marked, taken back, and only with a mark of +1 or -1
    Given the host of the pictures gives "storm.png" of the colour "3060C0"
    And the site "alpha" has the works:
      | work | title | tags  | annotation     | pictures  | review                       |
      | a8   | Storm | storm | A storm at sea | storm.png | The storm scene is wonderful |
    When the user marks the review of the work "a8" of "alpha" as one to pick the work for
    Then the marks on the work "a8" of "alpha" are:
      | review  | 1    |
      | picture | none |
    When the user takes back the mark of the review of the work "a8" of "alpha"
    And the user marks the picture 0 of the work "a8" of "alpha" as one to pass the work by
    Then the marks on the work "a8" of "alpha" are:
      | review  | none |
      | picture | -1   |
    When the user takes back the mark of the picture 0 of the work "a8" of "alpha"
    Then the marks on the work "a8" of "alpha" are:
      | review  | none |
      | picture | none |
    And marking on the work "a8" of "alpha" is refused:
      | what           | mark | refused as               |
      | review no-such | 1    | no such review           |
      | review r1      | 0    | a mark of +1 or -1 alone |
      | picture 7      | 1    | no such picture          |
