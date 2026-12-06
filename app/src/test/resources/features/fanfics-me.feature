Feature: fanfics.me read by its job and a work read anew
  fanfics.me is read by a job of its own besides the pages the extension sends: its catalogue, twenty cards a page,
  ordered by the time of the update. A work is read anew on the user's press: its own page, then its whole text in the
  site's reader. The site asked a request at a time, the pause the source's settings say apart.

  Background:
    Given the setting "requestDelayMs" of the site "fanfics.me" is "0"

  Scenario: The updates give every work of the catalogue's first page, each by its card, and what their fandoms are of
    Given the site answers "https://fanfics.me/find?reit1=0&page=1" with the page saved as "source-fanfics-me/pages/find.html"
    And the site answers "https://fanfics.me/fandoms_rating?page=1" with the page saved as "source-fanfics-me/pages/fandoms-rating.html"
    When the user loads the updates of "fanfics.me"
    Then the loading of "fanfics.me" ended with 5 new works and no error
    # The rating's first page tells it has 181: more than the fandoms of the works left to read, each read by its own
    And the site was asked for "https://fanfics.me/fandoms_rating?page=1" 1 times
    And the site was asked for "https://fanfics.me/fandoms_rating?page=2" 0 times
    And the work "247092" of "fanfics.me" is titled "Когда моя бабушка умрёт?"
    And the work "247092" of "fanfics.me" links to its page "https://fanfics.me/fic247092"

  Scenario: A work read anew gives the text of its chapters, of the site's reader
    Given the extension sends the page "https://fanfics.me/fic252474" saved as "source-fanfics-me/pages/fic.html"
    And the site answers "https://fanfics.me/fic252474" with the page saved as "source-fanfics-me/pages/fic.html"
    And the site answers "https://fanfics.me/read.php?id=252474" with the page saved as "source-fanfics-me/pages/read-whole.html"
    Then the work "252474" of "fanfics.me" has no text of its chapter "1"
    When the user asks for the work "252474" of "fanfics.me" anew
    Then the work "252474" of "fanfics.me" has the text of its chapter "1"
    And the work "252474" of "fanfics.me" is titled "Гарри Поттер и Миррина из Слизерина"

  Scenario: The whole catalogue gives every work of its pages, the fandoms of the works and their events read after it
    Given the site answers "https://fanfics.me/find?reit1=0&page=1" with the page saved as "source-fanfics-me/pages/find.html"
    And the site answers "https://fanfics.me/fandoms_rating?page=1" with the page saved as "source-fanfics-me/pages/fandoms-rating.html"
    When the user loads the whole catalogue of "fanfics.me"
    Then the catalogue of "fanfics.me" is loaded whole

  Scenario: A work's page tells the user logged in whether its author closed its comments, a guest's page nothing
    Given the extension sends the page "https://fanfics.me/fic252474" saved as "source-fanfics-me/pages/fic.html"
    Then the site of the work "252474" of "fanfics.me" says its number "commentsClosed" is "none"
    When the extension sends the page "https://fanfics.me/fic252474" saved as "source-fanfics-me/pages/fic-comments-open.html"
    Then the site of the work "252474" of "fanfics.me" says its number "commentsClosed" is "0"
    When the extension sends the page "https://fanfics.me/fic252474" saved as "source-fanfics-me/pages/fic-comments-closed.html"
    Then the site of the work "252474" of "fanfics.me" says its number "commentsClosed" is "1"
