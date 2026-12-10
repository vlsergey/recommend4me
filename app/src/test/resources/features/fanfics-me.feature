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
    Then the loading of "fanfics.me" shows:
      | state     | done |
      | new works | 5    |
      | errors    | 0    |
    # The rating's first page tells it has 181: more than the fandoms of the works left to read, each read by its own
    And the site was asked for "https://fanfics.me/fandoms_rating?page=1" 1 times
    And the site was asked for "https://fanfics.me/fandoms_rating?page=2" 0 times
    And the work "247092" of "fanfics.me" shows:
      | title | Когда моя бабушка умрёт?     |
      | link  | https://fanfics.me/fic247092 |

  Scenario: A work read anew gives the text of its chapters, of the site's reader
    Given the extension sends the page "https://fanfics.me/fic252474" saved as "source-fanfics-me/pages/fic.html"
    And the site answers "https://fanfics.me/fic252474" with the page saved as "source-fanfics-me/pages/fic.html"
    And the site answers "https://fanfics.me/read.php?id=252474" with the page saved as "source-fanfics-me/pages/read-whole.html"
    Then the work "252474" of "fanfics.me" has the texts of its chapters:
      | 1 | no |
    When the user asks for the work "252474" of "fanfics.me" anew
    Then the work "252474" of "fanfics.me" has the texts of its chapters:
      | 1 | yes |
    And the work "252474" of "fanfics.me" shows:
      | title | Гарри Поттер и Миррина из Слизерина |

  Scenario: A work of no chapter has its whole text in its description, its one part
    # A poem whose author wrote it in the description: the page offers nothing to read, the reader sends back to it
    Given the extension sends the page "https://fanfics.me/fic195754" saved as "source-fanfics-me/pages/fic-poem.html"
    Then the work "195754" of "fanfics.me" has the texts of its chapters:
      | 0 | yes |

  Scenario: The whole catalogue gives every work of its pages, the fandoms of the works and their events read after it
    Given the site answers "https://fanfics.me/find?reit1=0&page=1" with the page saved as "source-fanfics-me/pages/find.html"
    And the site answers "https://fanfics.me/fandoms_rating?page=1" with the page saved as "source-fanfics-me/pages/fandoms-rating.html"
    When the user loads the whole catalogue of "fanfics.me"
    Then the loading of "fanfics.me" shows:
      | catalogue | whole |

  Scenario: A work's page tells the user logged in whether its author closed its comments, a guest's page nothing
    Given the extension sends the page "https://fanfics.me/fic252474" saved as "source-fanfics-me/pages/fic.html"
    Then the site of the work "252474" of "fanfics.me" says:
      | commentsClosed | none |
    When the extension sends the page "https://fanfics.me/fic252474" saved as "source-fanfics-me/pages/fic-comments-open.html"
    Then the site of the work "252474" of "fanfics.me" says:
      | commentsClosed | no  |
    When the extension sends the page "https://fanfics.me/fic252474" saved as "source-fanfics-me/pages/fic-comments-closed.html"
    Then the site of the work "252474" of "fanfics.me" says:
      | commentsClosed | yes |

  Scenario: The site's own characters by their ids are its own, of their names: its 1 and 2 no original characters
    # Harry is the site's 1 and Hermione its 2; the original characters are the application's normalized 1 and 2
    Given the extension sends the page "https://fanfics.me/fic252474" saved as "source-fanfics-me/pages/fic-characters.html"
    Then the work "252474" of "fanfics.me" has of its pairing:
      | what          | values             |
      | name of 1     | Гарри Поттер       |
      | name key of 1 | none               |
      | name of 2     | Гермиона Грейнджер |
      | name key of 2 | none               |
