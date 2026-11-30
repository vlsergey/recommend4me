Feature: Ficbook read of the pages the extension sends
  Ficbook is read in the user's browser alone: the extension sends every page of it the user opens, and the
  application keeps what the page says of the works on it — no request of its own to the site.

  Scenario: A work's own page gives the work, the link to its page and its chapters
    When the extension sends the page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" saved as "source-ficbook/pages/readfic.html"
    Then the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" links to its page "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7"
    And the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" has 2 chapters, the first titled "1. Печенье и лекарства"
    And the address "https://ficbook.net/readfic/019fc2ac-ce89-7afa-aab8-b51d74fc50f7" finds the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" among the "books"

  Scenario: A fandom's list of works gives every work of it, a card each
    When the extension sends the page "https://ficbook.net/fanfiction/no_fandom/originals" saved as "source-ficbook/pages/fandom-originals.html"
    Then the work "019fc2ac-ce89-7afa-aab8-b51d74fc50f7" of "ficbook" is titled "Нас связали шрамами. Тихий дом (Том 1)"
    And the work "9876543" of "ficbook" links to its page "https://ficbook.net/readfic/9876543"
