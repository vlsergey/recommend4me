Feature: Ficbook read of the pages the extension sends
  Ficbook is read in the user's browser alone: the extension sends every page of it the user opens, and the
  application keeps what the page says of the works on it — no request of its own to the site.

  Scenario: A work's own page gives the work, the link to its page and its chapters
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic.html"
    Then the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" shows:
      | link          | https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7 |
      | chapters      | 2                                                                |
      | first chapter | 1. Печенье и лекарства                                           |
    And the works of "books" found for the link "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" are the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook"
    # The site lets the owner's account download no work: the extension offers no whole text
    And the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" offers no whole text

  Scenario: A work's direction, age rating and status are one each, kept in the work's row and found as any value of a facet
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic.html"
    Then the field "direction" of the works of "ficbook" offers to add:
      | typed | includes |
      |       | mixed    |
      | смеш  | mixed    |
    And the field "status" of the works of "ficbook" offers to add:
      | typed | includes |
      |       | finished |
    And the field "age-rating-site" of the works of "ficbook" offers to add:
      | typed | includes |
      | nc    | nc-17    |

  Scenario: A work's page the user sees logged in gives the user's marks of it, a page shown to anyone kept them
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic-logged-in.html"
    Then the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" shows:
      | marks on its site | liked yes, read yes |
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic.html"
    Then the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" shows:
      | marks on its site | liked yes, read yes |

  Scenario: A fandom's list of works gives every work of it, a card each
    When the extension sends the page "https://ficbook.net/fanfiction/no_fandom/originals" saved as "source-ficbook/pages/fandom-originals.html"
    Then the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" shows:
      | title | Нас связали шрамами. Тихий дом (Том 1) |
    And the work "9876543" of "ficbook" shows:
      | link | https://ficbook.net/readfic/9876543 |

  Scenario: A list's card gives a work's author alone, the co-authors and the betas its page gave kept
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic-coauthors.html"
    And the extension sends the page "https://ficbook.net/fanfiction/no_fandom/originals" saved as "source-ficbook/pages/fandom-originals.html"
    Then the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" shows:
      | authors | makedonskayawrites, Lorem |
    And the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" shows its beta:
      | Ipsum |
    And the site of the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" says:
      | author   | makedonskayawrites |
      | coauthor | Lorem              |
      | beta     | Ipsum              |
    And the site of the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" says, among others:
      | tag | Слоуберн |

  Scenario: A work's own page gives its authors whole, a co-author gone from it gone from the work
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic.html"
    Then the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" shows:
      | authors | makedonskayawrites |

  Scenario: A profile's list of the works an author co-wrote adds the author to the co-authors of each
    When the extension sends the page "https://ficbook.net/authors/4242/profile/coauthor" saved as "source-ficbook/pages/profile-coauthor.html"
    Then the work "9876543" of "ficbook" shows:
      | authors | Кто-то, Amet |
    And the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" shows:
      | authors | makedonskayawrites, Amet |

  Scenario: A profile's list of the works an author gamma-read adds the author to the gammas of each
    When the extension sends the page "https://ficbook.net/authors/4343/profile/gamma" saved as "source-ficbook/pages/profile-gamma.html"
    Then the work "5555001" of "ficbook" shows:
      | authors | Кто-то другой |
    And the work "5555001" of "ficbook" shows its gamma:
      | Dolor |

  Scenario: The menu of an author's profile counts the author's works of every role, each told against the works kept
    When the extension sends the page "https://ficbook.net/authors/4242/profile/coauthor" saved as "source-ficbook/pages/profile-coauthor.html"
    Then the page "https://ficbook.net/authors/4242" counts the author's works:
      | role     | on the site | kept |
      | author   | 3           | 0    |
      | coauthor | 2           | 2    |
      | beta     | 1           | 0    |
      | gamma    | 0           | 0    |

  Scenario: The user's word on a work's characters and age rating teaches their fields, the site's line of the cast read by the names' meaning
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic.html"
    And the user chooses the way "cast-name-vectors" the field "characters" of "ficbook" of "books" reads the cast
    And the user answers on the works of "ficbook":
      | work                                 | field      | value | answer |
      | 019fc2ac-ce89-7afa-aab8-b51d74fc50f7 | characters | Фрида | yes    |
      | 019fc2ac-ce89-7afa-aab8-b51d74fc50f7 | age-rating | r     | yes    |
    And the background has run
    Then the page of the models of "books" shows the field "characters" of "ficbook" learnt
    And the page of the models of "books" shows the field "age-rating" of "ficbook" learnt
    And the user chooses back the way the field "characters" of "ficbook" of "books" read the cast

  Scenario: The way a field reads the line of the cast is chosen, a way of no plugin refused, and chosen back
    When the user chooses the way "cast-line" the field "characters" of "ficbook" of "books" reads the cast
    Then a way "no-such-way" the field "characters" of "ficbook" of "books" reads the cast is refused
    And the user chooses back the way the field "characters" of "ficbook" of "books" read the cast

  Scenario: A work's header tells whether its author closed its comments, and how many there are either way
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic.html"
    Then the site of the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" says:
      | commentsClosed | no  |
      | comments       | 2 |
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic-comments-closed.html"
    Then the site of the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" says:
      | commentsClosed | yes |
      | comments       | 7 |

  @ci
  Scenario: A missing Ficbook page leaves the work readable and graded
    Given the extension sends the page "https://ficbook.net/readfic/8468796" saved as "source-ficbook/pages/8468796.html"
    When the user grades the work "8468796" of "ficbook" 4
    And the extension sends the page "https://ficbook.net/readfic/8468796" saved as "source-ficbook/pages/missing.html"
    And the background has run
    Then the work "8468796" of "ficbook" shows:
      | title            | Весеннее обострение |
      | unavailable      | NOT_FOUND           |
      | site unavailable | NOT_FOUND           |
      | chapters         | 1                   |
    And the work "8468796" of "ficbook" has the texts of its chapters:
      | text | yes |
    And the work "8468796" of "ficbook" has grade 4 and appears in the views "RATED, ALL"
    When the statement "UPDATE captured_page SET read_at = NULL WHERE url = 'https://ficbook.net/readfic/8468796'" is run on "ficbook/source"
    And the application starts again
    Then recent captures show "https://ficbook.net/readfic/8468796" as read for "Весеннее обострение"
    And the work "8468796" of "ficbook" shows:
      | unavailable | NOT_FOUND |
      | grade       | 4         |
    # Replay the October response as a fresh visit to exercise recovery.
    When the extension sends the page "https://ficbook.net/readfic/8468796" saved as "source-ficbook/pages/8468796.html"
    Then the work "8468796" of "ficbook" shows:
      | unavailable      | none |
      | site unavailable | none |
      | grade            | 4    |
