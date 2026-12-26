@ci
Feature: Keeping the saved pages needed to read a site's information again

  Scenario: An empty reader never replaces the last usable copy and a conflict awaits a retry
    When the extension sends the page "https://author.today/reader/101/9013" saved as "source-author-today/pages/reader-empty.html"
    Then recent captures omit "https://author.today/reader/101/9013"
    When the extension sends the page "https://author.today/reader/101/9013" saved as "source-author-today/pages/reader-desktop.html"
    And the extension sends the page "https://author.today/reader/101/9013" saved as "source-author-today/pages/reader-empty.html"
    Then recent captures include "https://author.today/reader/101/9013"
    When the extension sends the page "https://author.today/reader/101" saved as "source-author-today/pages/reader-switch.html"
    Then recent captures await a retry of "https://author.today/reader/101"
    When the application starts again
    Then recent captures await a retry of "https://author.today/reader/101"

  Scenario: Recovery keeps the original date and fills missing texts while discarding empty readers
    Given a plugin of "author.today" without keys kept "https://author.today/reader/101" saved as "source-author-today/pages/reader-mobile.html"
    And a plugin of "author.today" without keys kept "https://author.today/reader/101/9013" saved as "source-author-today/pages/reader-desktop.html"
    And a plugin of "author.today" without keys kept "https://author.today/reader/101/9014" saved as "source-author-today/pages/reader-empty.html"
    When the statement "UPDATE captured_page SET read_at = NULL, content_keys = ARRAY[] WHERE content_keys IS NULL" is run on "author.today/source"
    And the application starts again
    Then recent captures omit "https://author.today/reader/101/9014"
    And the work "101" of "author.today" has the texts of its chapters:
      | 9013 | yes |

  Scenario: Two captures of a co-author's list need one cleanup and leave the newer page
    Given a plugin of "ficbook" without keys kept "https://ficbook.net/authors/4242/profile/coauthor" saved as "source-ficbook/pages/profile-coauthor.html"
    When the extension sends the page "https://ficbook.net/authors/4242/profile/coauthor/" saved as "source-ficbook/pages/profile-coauthor.html"
    And the extension sends the page "https://ficbook.net/authors/4242/profile/coauthor?p=1" saved as "source-ficbook/pages/profile-coauthor.html"
    Then recent captures include "https://ficbook.net/authors/4242/profile/coauthor/"
    And recent captures include "https://ficbook.net/authors/4242/profile/coauthor?p=1"
    And the page of the background works lists:
      | work               | of    | site    | state   | for      | priority   |
      | cleanCapturedPages | books | ficbook | planned | pageKept | background |
    When the application starts again, the background not run yet
    Then the page of the background works lists:
      | work               | of    | site    | state   | for   | priority   |
      | cleanCapturedPages | books | ficbook | planned | start | background |
    When the background has run
    Then the graph of the background works tells "cleanCapturedPages" of "books" of "ficbook" done, with how long it worked
    And cleanup of "ficbook" reports removed pages
    And recent captures include "https://ficbook.net/authors/4242/profile/coauthor"
    And recent captures omit "https://ficbook.net/authors/4242/profile/coauthor/"
    And recent captures include "https://ficbook.net/authors/4242/profile/coauthor?p=1"
    And the work "9876543" of "ficbook" shows:
      | authors | Кто-то, Amet |
    When the application starts again, the background not run yet
    Then the page of the background works lists no work "cleanCapturedPages" of "books" to be done
