Feature: The pictures of the works, downloaded and analysed
  A site's page lists the pictures of a work — its cover, then its screenshots —; the background downloads them from
  the site, the picture encoder analyses every one it can decode, and of a work's screenshots it makes the set of them
  the model reads. Of the site of the tests "alpha", its pictures given by a host of their own.

  Scenario: A picture in AVIF, which ImageIO reads not, is decoded and analysed
    Given the host of the pictures gives "shore.avif" saved as "pictures/shore.avif"
    When the extension sends the page of the work "pv1" of "alpha" with the pictures "shore.avif"
    And the background has run
    Then the picture 0 of the work "pv1" of "alpha" is analysed

  Scenario: A picture no reader decodes is told so, the work's other pictures analysed
    Given the host of the pictures gives "pv2-cover.png" of the colour "f0e0d0"
    And the host of the pictures gives "pv2-broken.png" that is no picture
    When the extension sends the page of the work "pv2" of "alpha" with the pictures "pv2-cover.png,pv2-broken.png"
    And the background has run
    Then the picture 0 of the work "pv2" of "alpha" is analysed
    And the picture 1 of the work "pv2" of "alpha" is not analysed, told "cannot decode"

  Scenario: The screenshots of a work make the set of its screenshots
    Given the host of the pictures gives "pv3-cover.png" of the colour "d0f0e0"
    And the host of the pictures gives "pv3-dawn.png" of the colour "f0d040"
    And the host of the pictures gives "pv3-dusk.png" of the colour "402060"
    When the extension sends the page of the work "pv3" of "alpha" with the pictures "pv3-cover.png,pv3-dawn.png,pv3-dusk.png"
    And the background has run
    Then the picture 2 of the work "pv3" of "alpha" is analysed
    And the work "pv3" of "alpha" has the set of its screenshots
