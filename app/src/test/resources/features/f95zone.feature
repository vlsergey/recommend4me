Feature: f95zone's catalogue loaded by its job
  f95zone is read by a job of its own besides the pages the extension sends: its feed of the latest updates page by
  page, then the thread page of every game it found; the site asked with the pause the source's settings say, a request
  it does not answer asked again after ten such pauses.

  Background:
    Given the setting "requestDelayMs" of the site "f95zone" is "0"
    And the site answers "https://f95zone.to/sam/latest_alpha/latest_data.php?cmd=list&cat=games&page=1&sort=date&rows=90" with the page saved as "source-f95zone/pages/feed-1.json"
    And the site answers "https://f95zone.to/threads/317174/" with the page saved as "source-f95zone/pages/threads/317174.html"
    And the site answers "https://f95zone.to/threads/29654/" with the page saved as "source-f95zone/pages/threads/29654-guest.html"

  Scenario: The whole catalogue gives every game of the feed, each read of its thread page
    When the user loads the whole catalogue of "f95zone"
    Then the loading of "f95zone" shows:
      | state     | done  |
      | new works | 2     |
      | errors    | 0     |
      | catalogue | whole |
    And the work "317174" of "f95zone" shows:
      | title | Sit Amet |
    And the work "29654" of "f95zone" shows:
      | link | https://f95zone.to/threads/29654/ |

  Scenario: A thread the site does not answer at first is asked again, after the wait the pause of the settings makes
    Given the setting "cookie" of the site "f95zone" is "xf_user=1"
    And the site answers "https://f95zone.to/sam/latest_alpha/" with the page saved as "source-f95zone/pages/latest-alpha.html"
    And the site does not answer the first request of "https://f95zone.to/threads/29654/"
    When the user loads the updates of "f95zone"
    Then the loading of "f95zone" shows:
      | state  | done |
      | errors | 0    |
    And the site was asked for "https://f95zone.to/threads/29654/" 2 times

  Scenario: A loading the user cancels before it reads ends cancelled
    When the user starts loading the updates of "f95zone"
    And the user cancels the loading of "f95zone"
    Then the loading of "f95zone" shows:
      | state | being cancelled |
    When the background has run
    Then the loading of "f95zone" shows:
      | state | cancelled |

  Scenario: The updates read with a session name the tags by the site's dictionary, a thread the site refuses an error
    Given the setting "cookie" of the site "f95zone" is "xf_user=1"
    And the site answers "https://f95zone.to/sam/latest_alpha/" with the page saved as "source-f95zone/pages/latest-alpha.html"
    And the site answers nothing at "https://f95zone.to/threads/29654/"
    When the user loads the updates of "f95zone"
    Then the loading of "f95zone" shows:
      | state  | done |
      | errors | 1    |
    And the work "317174" of "f95zone" shows its engine:
      | Ren'Py |

  Scenario: A feed the site has not ends the loading failed, telling the site's answer
    Given the site answers nothing at "https://f95zone.to/sam/latest_alpha/latest_data.php?cmd=list&cat=games&page=1&sort=date&rows=90"
    When the user loads the updates of "f95zone"
    Then the loading of "f95zone" shows:
      | state   | failed   |
      | failure | HTTP 404 |

  Scenario: A cookie the site does not take leaves the tags their names, and the loading tells so
    Given the setting "cookie" of the site "f95zone" is "xf_user=expired"
    When the user loads the updates of "f95zone"
    Then the loading of "f95zone" shows:
      | state   | done           |
      | message | cookieRejected |

  Scenario: The latest updates page the extension sends names the tags and the prefixes
    When the user loads the whole catalogue of "f95zone"
    And the extension sends the page "https://f95zone.to/sam/latest_alpha/" saved as "source-f95zone/pages/latest-alpha.html"
    Then the work "317174" of "f95zone" shows its engine:
      | Ren'Py |

  Scenario: A game's reviews are read in the background, as its thread page counts them
    Given the site answers "https://f95zone.to/threads/210009/reviews/?sort=newest" with the page saved as "source-f95zone/pages/reviews/159108-page1.html"
    And the site answers "https://f95zone.to/threads/210009/reviews/page-2?sort=newest" with the page saved as "source-f95zone/pages/reviews/159108-before.html"
    When the extension sends the page "https://f95zone.to/threads/210009/" saved as "source-f95zone/pages/threads/210009.html"
    And the background has run
    Then the work "210009" of "f95zone" shows:
      | reviews          | 2           |
      | review 371318 by | ReviewerOne |

  Scenario: A game asked for anew is read of its thread page again
    When the user loads the whole catalogue of "f95zone"
    And the user asks for the work "317174" of "f95zone" anew
    Then the work "317174" of "f95zone" shows:
      | title | Sit Amet |

  Scenario: The list of the games filters by the site's engine, a game of none named by the site's own word
    Then the list of "games" filters, among others, by:
      | filter         | language | named  | none named    |
      | f95zone.engine | en       | Engine | Not specified |
      | f95zone.engine | ru       | Движок | Не указан     |

  Scenario: With no session the tags are named by the thread pages, the one name the games of a tag share, again at every loading
    Given the site answers "https://f95zone.to/sam/latest_alpha/latest_data.php?cmd=list&cat=games&page=1&sort=date&rows=90" with the page saved as "source-f95zone/pages/feed-tags.json"
    And the site answers "https://f95zone.to/threads/210009/" with the page saved as "source-f95zone/pages/threads/210009.html"
    When the user loads the whole catalogue of "f95zone"
    Then the site of the work "29654" of "f95zone" says:
      | tag | 3dcg, fantasy |
    When the user loads the updates of "f95zone"
    Then the site of the work "29654" of "f95zone" says:
      | tag | 3dcg, fantasy |
