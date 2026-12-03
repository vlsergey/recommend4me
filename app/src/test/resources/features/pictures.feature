Feature: The pictures of the works, downloaded and analysed
  A site's page lists the pictures of a work — its cover, then its screenshots —; the background downloads them from
  the site, and the picture encoder analyses every one it can decode. Of the site of the tests "alpha", its pictures
  given by a host of their own.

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

