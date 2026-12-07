Feature: The pictures of the works, downloaded and analysed
  A site's page lists the pictures of a work — its cover, then its screenshots —; the background downloads them from
  the site — one not given tried again later —, the picture encoder analyses every one it can decode — one downloaded
  when the application stopped, after it starts again —, and of a work's screenshots it makes the set of them the model
  reads. Of the site of the tests "alpha", its pictures given by a host of their own.

  Scenario: A picture in AVIF, which ImageIO reads not, is decoded and analysed
    Given the host of the pictures gives:
      | picture    | as                           |
      | shore.avif | the file pictures/shore.avif |
    When the extension sends the works of "alpha":
      | work | pictures   |
      | pv1  | shore.avif |
    And the background has run
    Then the pictures of the work "pv1" of "alpha" are:
      | analysed | told |
      | yes      |      |

  Scenario: A picture no reader decodes is told so, the work's other pictures analysed
    Given the host of the pictures gives:
      | picture        | as                |
      | pv2-cover.png  | the colour f0e0d0 |
      | pv2-broken.png | no picture        |
    When the extension sends the works of "alpha":
      | work | pictures                     |
      | pv2  | pv2-cover.png,pv2-broken.png |
    And the background has run
    Then the pictures of the work "pv2" of "alpha" are:
      | analysed | told          |
      | yes      |               |
      | no       | cannot decode |

  Scenario: The screenshots of a work make the set of its screenshots
    Given the host of the pictures gives:
      | picture       | as                |
      | pv3-cover.png | the colour d0f0e0 |
      | pv3-dawn.png  | the colour f0d040 |
      | pv3-dusk.png  | the colour 402060 |
    When the extension sends the works of "alpha":
      | work | pictures                                |
      | pv3  | pv3-cover.png,pv3-dawn.png,pv3-dusk.png |
    And the background has run
    Then the pictures of the work "pv3" of "alpha" are:
      | analysed | told |
      | yes      |      |
      | yes      |      |
      | yes      |      |
    And the work "pv3" of "alpha" has the set of its screenshots

  Scenario: A picture in AVIF of ten bits a channel is decoded and analysed
    Given the host of the pictures gives:
      | picture       | as                          |
      | pv4-tide.avif | the file pictures/tide.avif |
    When the extension sends the works of "alpha":
      | work | pictures      |
      | pv4  | pv4-tide.avif |
    And the background has run
    Then the pictures of the work "pv4" of "alpha" are:
      | analysed | told |
      | yes      |      |

  Scenario: A picture the host did not give the first time is downloaded again and analysed
    Given the host of the pictures gives:
      | picture       | as                     |
      | pv5-cover.png | the colour c0d0f0      |
      | pv5-cover.png | nothing the first time |
    When the extension sends the works of "alpha":
      | work | pictures      |
      | pv5  | pv5-cover.png |
    And the background has run
    Then the pictures of the work "pv5" of "alpha" are:
      | analysed | told |
      | yes      |      |

  Scenario: A picture downloaded when the application stopped is analysed after it starts again
    Given the host of the pictures gives:
      | picture       | as                |
      | pv6-cover.png | the colour e0c0a0 |
    When the extension sends the works of "alpha":
      | work | pictures      |
      | pv6  | pv6-cover.png |
    And the pictures listed are downloaded and the application stops before it analyses them
    Then the pictures of the work "pv6" of "alpha" are:
      | analysed | told |
      | no       |      |
    When the application starts again
    Then the pictures of the work "pv6" of "alpha" are:
      | analysed | told |
      | yes      |      |
