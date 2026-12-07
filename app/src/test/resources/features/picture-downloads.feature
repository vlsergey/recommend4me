Feature: A work's picture downloaded once
  A work's picture is downloaded from the host of the pictures once and served from its file after; its original, not
  kept, is asked of the site; one the host has not, the browser is sent to the host for it.

  Scenario: A picture is downloaded once and served from its file after, one the host has not sent to the host
    Given the host of the pictures gives "pic-dl.png" of the colour "3060C1"
    And the extension sends the works of "alpha":
      | work | title | tags  | annotation          | pictures   |
      | a9   | Cover | cover | A work with a cover | pic-dl.png |
    And the requests of the host of the pictures are counted from now
    Then the browser asking for the pictures of the work "a9" of "alpha" is given:
      | picture | size     | given                          |
      | 0       | shown    | its file, of the colour 3060C1 |
      | 0       | shown    | its file, of the colour 3060C1 |
      | 0       | original | sent to the site               |
    And the host of the pictures was asked for "pic-dl.png" alone since counted
    When the extension sends the works of "alpha":
      | work | title | tags  | annotation          | pictures |
      | a11  | Cover | cover | A work with a cover | lost.png |
    Then the browser asking for the pictures of the work "a11" of "alpha" is given:
      | picture | size  | given                       |
      | 0       | shown | sent to the host's lost.png |
      | 3       | shown | refused, no such picture    |
