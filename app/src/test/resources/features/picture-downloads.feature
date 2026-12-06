Feature: A work's picture downloaded once
  A work's picture is downloaded from the host of the pictures once and served from its file after; its original, not
  kept, is asked of the site; one the host has not, the browser is sent to the host for it.

  Scenario: A picture is downloaded once and served from its file after, one the host has not sent to the host
    Given the host of the pictures gives "pic-dl.png" of the colour "3060C1"
    And the site "alpha" has the work "a9" of the picture "pic-dl.png"
    And the requests of the host of the pictures are counted from now
    Then the picture 0 of the work "a9" of "alpha" is given of its file, of the colour "3060C1"
    And the picture 0 of the work "a9" of "alpha" is given of its file, of the colour "3060C1"
    And the host of the pictures was asked for "pic-dl.png" alone since counted
    And the original of the picture 0 of the work "a9" of "alpha" is asked of the site
    Given the site "alpha" has the work "a11" of the picture "lost.png"
    Then the browser is sent for the picture 0 of the work "a11" of "alpha" to the host's "lost.png"
    And there is no picture 3 of the work "a11" of "alpha"
