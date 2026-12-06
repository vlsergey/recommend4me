Feature: The pictures of the works, downloaded and analysed
  A site's page lists the pictures of a work — its cover, then its screenshots —; the background downloads them from
  the site — one not given tried again later —, the picture encoder analyses every one it can decode — one downloaded
  when the application stopped, after it starts again —, and of a work's screenshots it makes the set of them the model
  reads. Of the site of the tests "alpha", its pictures given by a host of their own.

  Scenario: A picture in AVIF, which ImageIO reads not, is decoded and analysed
    Given the host of the pictures gives "shore.avif" saved as "pictures/shore.avif"
    When the extension sends the works of "alpha":
      | work | pictures   |
      | pv1  | shore.avif |
    And the background has run
    Then the picture 0 of the work "pv1" of "alpha" is analysed

  Scenario: A picture no reader decodes is told so, the work's other pictures analysed
    Given the host of the pictures gives "pv2-cover.png" of the colour "f0e0d0"
    And the host of the pictures gives "pv2-broken.png" that is no picture
    When the extension sends the works of "alpha":
      | work | pictures                     |
      | pv2  | pv2-cover.png,pv2-broken.png |
    And the background has run
    Then the picture 0 of the work "pv2" of "alpha" is analysed
    And the picture 1 of the work "pv2" of "alpha" is not analysed, told "cannot decode"

  Scenario: The screenshots of a work make the set of its screenshots
    Given the host of the pictures gives "pv3-cover.png" of the colour "d0f0e0"
    And the host of the pictures gives "pv3-dawn.png" of the colour "f0d040"
    And the host of the pictures gives "pv3-dusk.png" of the colour "402060"
    When the extension sends the works of "alpha":
      | work | pictures                                |
      | pv3  | pv3-cover.png,pv3-dawn.png,pv3-dusk.png |
    And the background has run
    Then the picture 2 of the work "pv3" of "alpha" is analysed
    And the work "pv3" of "alpha" has the set of its screenshots

  Scenario: A picture in AVIF of ten bits a channel is decoded and analysed
    Given the host of the pictures gives "pv4-tide.avif" saved as "pictures/tide.avif"
    When the extension sends the works of "alpha":
      | work | pictures      |
      | pv4  | pv4-tide.avif |
    And the background has run
    Then the picture 0 of the work "pv4" of "alpha" is analysed

  Scenario: A picture the host did not give the first time is downloaded again and analysed
    Given the host of the pictures gives "pv5-cover.png" of the colour "c0d0f0"
    And the host of the pictures does not answer "pv5-cover.png" the first time
    When the extension sends the works of "alpha":
      | work | pictures      |
      | pv5  | pv5-cover.png |
    And the background has run
    Then the picture 0 of the work "pv5" of "alpha" is analysed

  Scenario: A picture downloaded when the application stopped is analysed after it starts again
    Given the host of the pictures gives "pv6-cover.png" of the colour "e0c0a0"
    When the extension sends the works of "alpha":
      | work | pictures      |
      | pv6  | pv6-cover.png |
    And the pictures listed are downloaded and the application stops before it analyses them
    Then the picture 0 of the work "pv6" of "alpha" is not analysed yet
    When the application starts again
    Then the picture 0 of the work "pv6" of "alpha" is analysed
