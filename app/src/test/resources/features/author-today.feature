Feature: Author.Today read of the pages the extension sends
  Author.Today is read in the user's browser alone: the extension sends every page of it the user opens — a genre's
  list, a work's page, its reviews, a review's own page — and the application keeps what the page says of its works.

  Scenario: A work's page gives the work and its chapters, the locked one left out
    When the extension sends the page "https://author.today/work/661269" saved as "source-author-today/pages/work-661269.html"
    Then the work "661269" of "author.today" shows:
      | title         | Ученик Белого Дьявола - 9 |
      | chapters      | 3                         |
      | first chapter | Глава 1. Прикрывая тылы   |

  Scenario: A work's reviews come as excerpts, a review's own page gives it whole
    Given the extension sends the page "https://author.today/work/216859" saved as "source-author-today/pages/work-216859.html"
    When the extension sends the page "https://author.today/work/216859/reviews" saved as "source-author-today/pages/work-216859-reviews.html"
    Then the work "216859" of "author.today" shows:
      | reviews          | 12                 |
      | review 913603 by | Владислав Мкртчьян |
    And the review "913603" of the work "216859" of "author.today" is shown an excerpt
    When the extension sends the page "https://author.today/review/913603" saved as "source-author-today/pages/review-913603.html"
    Then the review "913603" of the work "216859" of "author.today" is shown whole

  Scenario: A work downloaded whole gives each chapter of its table of contents its text, a book of other chapters none
    Given the extension sends the page "https://author.today/work/216859" saved as "source-author-today/pages/work-216859.html"
    Then the page "https://author.today/work/216859" offers the whole text at "https://author.today/work/download?id=216859&type=fb2&trial=False&withoutImages=True", 0 of its 11 chapters with text
    When the extension sends the page "https://author.today/work/download?id=216859&type=fb2&trial=False&withoutImages=False" saved as "source-author-today/pages/download-216859-other.fb2"
    Then the work "216859" of "author.today" has the texts of its chapters:
      | 1943429 | no |
      | 1960857 | no |
    When the extension sends the page "https://author.today/work/download?id=216859&type=fb2&trial=False&withoutImages=False" saved as "source-author-today/pages/download-216859.fb2"
    Then the work "216859" of "author.today" has the texts of its chapters:
      | 1943429 | yes |
      | 1960857 | yes |
    And the page "https://author.today/work/216859" offers the whole text at "https://author.today/work/download?id=216859&type=fb2&trial=False&withoutImages=True", 11 of its 11 chapters with text

  Scenario: A list's cards tell whether the full text of a work is paid for
    When the extension sends the page "https://author.today/work/genre/fantasy" saved as "source-author-today/pages/genre-fantasy.html"
    Then the site of the work "661269" of "author.today" says:
      | paid | да |
    And the site of the work "659887" of "author.today" says:
      | paid | нет |
    When the extension sends the page "https://author.today/work/series/61877" saved as "source-author-today/pages/series-61877.html"
    Then the site of the work "673521" of "author.today" says:
      | paid | да |
    And the site of the work "682276" of "author.today" says:
      | paid | нет |

  Scenario: The page of a work the user bought tells it to the user logged in, a guest's page of it leaves it bought
    When the extension sends the page "https://author.today/work/961269" saved as "source-author-today/pages/work-661269-bought.html"
    Then the site of the work "961269" of "author.today" says:
      | paid   | да |
      | bought | да |
    When the extension sends the page "https://author.today/work/961269" saved as "source-author-today/pages/work-661269.html"
    Then the site of the work "961269" of "author.today" says:
      | bought | да |

  Scenario: The list of the books is filtered by the paid access and by the access paid, of a site that has them
    Then the list of "books" filters, among others, by:
      | filter | told by               | language | none named |
      | paid   | standard:facet.paid   | ru       | Неизвестно |
      | bought | standard:facet.bought | ru       | Неизвестно |

  Scenario: A card's "18+" is the site's flag, and the age ratings the work may have are read of it
    When the extension sends the page "https://author.today/work/genre/fantasy" saved as "source-author-today/pages/genre-fantasy.html"
    Then the site of the work "661269" of "author.today" says:
      | adult           | нет         |
      | age-rating-site | G, PG-13, R |
    And the site of the work "657555" of "author.today" says:
      | adult           | да           |
      | age-rating-site | NC-17, NC-21 |

  Scenario: The menu of an author's page counts the author's works
    When the extension sends the page "https://author.today/u/denratmanov/series" saved as "source-author-today/pages/user-series.html"
    # The works the source keeps of the author are of the scenarios of other pages too
    Then the page "https://author.today/u/denratmanov" counts the author's works:
      | role   | on the site |
      | author | 49          |
