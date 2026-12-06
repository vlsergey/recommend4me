Feature: An AO3 work read anew
  A work of the Archive of Our Own is read anew on the user's press: its whole page, every chapter on it, the adult
  works' warning passed. The site asked a request at a time, the pause the source's settings say apart.

  Background:
    Given the setting "requestDelayMs" of the site "ao3" is "0"
    And the site answers "https://archiveofourown.org/works/93948516?view_adult=true&view_full_work=true" with the page saved as "source-ao3/pages/full.html"

  Scenario: A work known by one chapter's page read anew gives the text of every chapter
    Given the extension sends the page "https://archiveofourown.org/works/93948516/chapters/250718281" saved as "source-ao3/pages/work.html"
    Then the work "93948516" of "ao3" has no text of its chapter "251408676"
    When the user asks for the work "93948516" of "ao3" anew
    Then the work "93948516" of "ao3" has the text of its chapter "251408676"
    And the work "93948516" of "ao3" is titled "We're Not Saints"

  Scenario: A work's page showing none of its other tags - the user may hide them on the site - keeps those read before
    Given the extension sends the page "https://archiveofourown.org/works/93948516/chapters/250718281" saved as "source-ao3/pages/work.html"
    When the extension sends the page "https://archiveofourown.org/works/93948516/chapters/250718281" saved as "source-ao3/pages/work-no-other-tags.html"
    Then the site of the work "93948516" of "ao3" says its "tag" include "Partners in Crime"
    And the site of the work "93948516" of "ao3" says its "tag" include "Creator Chose Not To Use Archive Warnings"

  Scenario: A work only the archive's users may comment on has its comments open, one no one may comment on closed
    Given the extension sends the page "https://archiveofourown.org/works/93948516/chapters/250718281" saved as "source-ao3/pages/work.html"
    Then the site of the work "93948516" of "ao3" says its number "commentsClosed" is "0"
    When the extension sends the page "https://archiveofourown.org/works/93948516/chapters/250718281" saved as "source-ao3/pages/work-comments-closed.html"
    Then the site of the work "93948516" of "ao3" says its number "commentsClosed" is "1"
