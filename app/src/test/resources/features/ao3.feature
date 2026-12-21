Feature: An AO3 work read anew
  A work of the Archive of Our Own is read anew on the user's press: its whole page, every chapter on it, the adult
  works' warning passed. The site asked a request at a time, the pause the source's settings say apart.

  Background:
    Given the setting "requestDelayMs" of the site "ao3" is "0"
    And the site answers "https://archiveofourown.org/works/93948516?view_adult=true&view_full_work=true" with the page saved as "source-ao3/pages/full.html"

  Scenario: A work known by one chapter's page read anew gives the text of every chapter
    Given the extension sends the page "https://archiveofourown.org/works/93948516/chapters/250718281" saved as "source-ao3/pages/work.html"
    Then the work "93948516" of "ao3" has the texts of its chapters:
      | 251408676 | no |
    When the user asks for the work "93948516" of "ao3" anew
    Then the work "93948516" of "ao3" has the texts of its chapters:
      | 251408676 | yes |
    And the work "93948516" of "ao3" shows:
      | title | We're Not Saints |

  @ci
  Scenario: AO3 can reread a downloaded work offline after a parser fix
    Given the extension sends the page "https://archiveofourown.org/works/93948516/chapters/250718281" saved as "source-ao3/pages/work.html"
    When the user asks for the work "93948516" of "ao3" anew
    Then recent captures show "https://archiveofourown.org/works/93948516?view_adult=true&view_full_work=true" as read for "We're Not Saints"
    When the statement "UPDATE captured_page SET read_at = NULL WHERE url = 'https://archiveofourown.org/works/93948516?view_adult=true&view_full_work=true'" is run on "ao3/source"
    Then recent captures show "https://archiveofourown.org/works/93948516?view_adult=true&view_full_work=true" as unread for "We're Not Saints"
    When the application starts again
    Then recent captures show "https://archiveofourown.org/works/93948516?view_adult=true&view_full_work=true" as read for "We're Not Saints"
    And the site was asked for "https://archiveofourown.org/works/93948516?view_adult=true&view_full_work=true" 1 times

  # AO3 returned this 429 to GET /works/0?view_adult=true&view_full_work=true on 2026-12-21.
  # The capture redacts the two cookie values and the request identifier. Replay it for a work already in the library.
  Scenario: AO3 limits downloads without saying when to retry
    Given the extension sends the page "https://archiveofourown.org/works/93948516/chapters/250718281" saved as "source-ao3/pages/work.html"
    And the site answers "https://archiveofourown.org/works/93948516?view_adult=true&view_full_work=true" with the HTTP response saved as "source-ao3/answers/overloaded.http"
    Then refreshing the work "93948516" of "ao3" reports a download limit without a retry time
    And the site was asked for "https://archiveofourown.org/works/93948516?view_adult=true&view_full_work=true" 1 times
    And the work "93948516" of "ao3" has the texts of its chapters:
      | 250718281 | yes |

  Scenario: A work's page showing none of its other tags - the user may hide them on the site - keeps those read before
    Given the extension sends the page "https://archiveofourown.org/works/93948516/chapters/250718281" saved as "source-ao3/pages/work.html"
    When the extension sends the page "https://archiveofourown.org/works/93948516/chapters/250718281" saved as "source-ao3/pages/work-no-other-tags.html"
    Then the site of the work "93948516" of "ao3" says, among others:
      | tag | Partners in Crime                         |
      | tag | Creator Chose Not To Use Archive Warnings |

  Scenario: A work only the archive's users may comment on has its comments open, one no one may comment on closed
    Given the extension sends the page "https://archiveofourown.org/works/93948516/chapters/250718281" saved as "source-ao3/pages/work.html"
    Then the site of the work "93948516" of "ao3" says:
      | commentsClosed | no  |
    When the extension sends the page "https://archiveofourown.org/works/93948516/chapters/250718281" saved as "source-ao3/pages/work-comments-closed.html"
    Then the site of the work "93948516" of "ao3" says:
      | commentsClosed | yes |
