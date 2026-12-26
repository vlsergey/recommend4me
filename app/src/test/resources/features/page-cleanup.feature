@ci
Feature: Keeping the saved pages needed to read a site's information again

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
