Feature: Ficbook read of the pages the extension sends
  Ficbook is read in the user's browser alone: the extension sends every page of it the user opens, and the
  application keeps what the page says of the works on it — no request of its own to the site.

  Scenario: A work's own page gives the work, the link to its page and its chapters
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic.html"
    Then the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" links to its page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7"
    And the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" has 2 chapters, the first titled "1. Печенье и лекарства"
    And the address "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" finds the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" among the "books"

  Scenario: A work's direction, age rating and status are one each, kept in the work's row and found as any value of a facet
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic.html"
    Then the values of the "direction" of "ficbook" found by "" to add to a work include "mixed"
    And the values of the "direction" of "ficbook" found by "смеш" to add to a work include "mixed"
    And the values of the "status" of "ficbook" found by "" to add to a work include "finished"
    And the values of the "age-rating-site" of "ficbook" found by "nc" to add to a work include "nc-17"

  Scenario: A work's page the user sees logged in gives the user's marks of it, a page shown to anyone kept them
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic-logged-in.html"
    Then the user's marks of the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" on its site are "liked yes, read yes"
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic.html"
    Then the user's marks of the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" on its site are "liked yes, read yes"

  Scenario: A fandom's list of works gives every work of it, a card each
    When the extension sends the page "https://ficbook.net/fanfiction/no_fandom/originals" saved as "source-ficbook/pages/fandom-originals.html"
    Then the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" is titled "Нас связали шрамами. Тихий дом (Том 1)"
    And the work "9876543" of "ficbook" links to its page "https://ficbook.net/readfic/9876543"

  Scenario: A list's card gives a work's author alone, the co-authors and the betas its page gave kept
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic-coauthors.html"
    And the extension sends the page "https://ficbook.net/fanfiction/no_fandom/originals" saved as "source-ficbook/pages/fandom-originals.html"
    Then the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" is by "makedonskayawrites, Lorem"
    And the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" has the "beta" "Ipsum"
    And the site of the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" says its "author" are "makedonskayawrites"
    And the site of the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" says its "coauthor" are "Lorem"
    And the site of the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" says its "beta" are "Ipsum"
    And the site of the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" says its "tag" include "Слоуберн"

  Scenario: A work's own page gives its authors whole, a co-author gone from it gone from the work
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic.html"
    Then the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" is by "makedonskayawrites"

  Scenario: A profile's list of the works an author co-wrote adds the author to the co-authors of each
    When the extension sends the page "https://ficbook.net/authors/4242/profile/coauthor" saved as "source-ficbook/pages/profile-coauthor.html"
    Then the work "9876543" of "ficbook" is by "Кто-то, Amet"
    And the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" is by "makedonskayawrites, Amet"

  Scenario: A profile's list of the works an author gamma-read adds the author to the gammas of each
    When the extension sends the page "https://ficbook.net/authors/4343/profile/gamma" saved as "source-ficbook/pages/profile-gamma.html"
    Then the work "5555001" of "ficbook" is by "Кто-то другой"
    And the work "5555001" of "ficbook" has the "gamma" "Dolor"

  Scenario: The menu of an author's profile counts the author's works of every role, each told against the works kept
    When the extension sends the page "https://ficbook.net/authors/4242/profile/coauthor" saved as "source-ficbook/pages/profile-coauthor.html"
    Then the page "https://ficbook.net/authors/4242" counts the author's works "author 3 kept 0, coauthor 2 kept 2, beta 1 kept 0, gamma 0 kept 0"

  Scenario: The user's word on a work's characters and age rating teaches their fields, the site's line of the cast read by the names' meaning
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic.html"
    And the user chooses the way "cast-name-vectors" the field "characters" of "ficbook" of "books" reads the cast
    And the user adds to the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" the "characters" named "Фрида"
    And the user adds to the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" the "age-rating" "r"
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
    Then the site of the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" says its number "commentsClosed" is "0"
    And the site of the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" says its number "comments" is "2"
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic-comments-closed.html"
    Then the site of the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" says its number "commentsClosed" is "1"
    And the site of the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" says its number "comments" is "7"
