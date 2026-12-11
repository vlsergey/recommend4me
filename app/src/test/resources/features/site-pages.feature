@ci
Feature: A site's pages kept, read again, and loaded on the user's press alone
  The pages a site's plugin keeps are read again when they are unread, not by a version of the way of reading them
  (owner, 2026-12-09): as the plugin comes to read its pages otherwise, the owner marks them unread by a statement on
  the source's database, and the application reads them again as it starts; when the site changed the form of its
  pages, a page is read by the way of the day it was downloaded. A work graded asks the site for nothing: its page is
  loaded on the user's press alone. The site "alpha" reads its pages in capitals by its new way.

  Scenario: The kept pages are read again by the way of reading the site has now once they are marked unread
    Given the site "alpha" has the works:
      | work | title         | tags    |
      | a7   | Quiet harbour | harbour |
    When the plugin of "alpha" is changed to read its pages a new way
    Then the work "a7" of "alpha" shows:
      | title | Quiet harbour |
    When the statement "UPDATE captured_page SET read_at = NULL" is run on "alpha/source"
    And the application starts again
    Then the work "a7" of "alpha" shows:
      | title | QUIET HARBOUR |

  Scenario: A kept page is read again by the way of reading of the day it was downloaded
    Given the site "alpha" has the works:
      | work | title    | tags    |
      | a10  | Calm bay | harbour |
    When the plugin of "alpha" is changed to read the pages downloaded from tomorrow a new way
    And the statement "UPDATE captured_page SET read_at = NULL" is run on "alpha/source"
    And the application starts again
    Then the work "a10" of "alpha" shows:
      | title | Calm bay |
    When the plugin of "alpha" is changed to read the pages downloaded since yesterday a new way
    And the statement "UPDATE captured_page SET read_at = NULL" is run on "alpha/source"
    And the application starts again
    Then the work "a10" of "alpha" shows:
      | title | CALM BAY |

  Scenario: A work graded asks the site for nothing
    Given the site "beta" has the works:
      | work | title | tags  |
      | b5   | Deep  | depth |
    When the user grades the work "b5" of "beta" 5
    And the background has run
    # The site's whole page, loaded on the user's press alone, would have told another annotation
    Then the site of the work "b5" of "beta" says:
      | annotation | A tale of Deep |
    And the user takes back the grades of the works "b5" of "beta"
