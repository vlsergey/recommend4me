Feature: Author.Today read of the pages the extension sends
  Author.Today is read in the user's browser alone: the extension sends every page of it the user opens — a genre's
  list, a work's page, its reviews, a review's own page — and the application keeps what the page says of its works.

  Scenario: A work's page gives the work and its chapters, the locked one left out
    When the extension sends the page "https://author.today/work/661269" saved as "source-author-today/pages/work-661269.html"
    Then the work "661269" of "author.today" is titled "Ученик Белого Дьявола - 9"
    And the work "661269" of "author.today" has 3 chapters, the first titled "Глава 1. Прикрывая тылы"

  Scenario: A work's reviews come as excerpts, a review's own page gives it whole
    Given the extension sends the page "https://author.today/work/216859" saved as "source-author-today/pages/work-216859.html"
    When the extension sends the page "https://author.today/work/216859/reviews" saved as "source-author-today/pages/work-216859-reviews.html"
    Then the work "216859" of "author.today" has 12 reviews, the review "913603" by "Владислав Мкртчьян"
    And the review "913603" of the work "216859" of "author.today" ends with "..."
    When the extension sends the page "https://author.today/review/913603" saved as "source-author-today/pages/review-913603.html"
    Then the review "913603" of the work "216859" of "author.today" no longer ends with "..."

  Scenario: A list's cards tell whether the full text of a work is paid for
    When the extension sends the page "https://author.today/work/genre/fantasy" saved as "source-author-today/pages/genre-fantasy.html"
    Then the site of the work "661269" of "author.today" says its "paid" are "да"
    And the site of the work "659887" of "author.today" says its "paid" are "нет"
    When the extension sends the page "https://author.today/work/series/61877" saved as "source-author-today/pages/series-61877.html"
    Then the site of the work "673521" of "author.today" says its "paid" are "да"
    And the site of the work "682276" of "author.today" says its "paid" are "нет"

  Scenario: The page of a work the user bought tells it to the user logged in, a guest's page of it leaves it bought
    When the extension sends the page "https://author.today/work/961269" saved as "source-author-today/pages/work-661269-bought.html"
    Then the site of the work "961269" of "author.today" says its "paid" are "да"
    And the site of the work "961269" of "author.today" says its "bought" are "да"
    When the extension sends the page "https://author.today/work/961269" saved as "source-author-today/pages/work-661269.html"
    Then the site of the work "961269" of "author.today" says its "bought" are "да"

  Scenario: The list of the books is filtered by the paid access and by the access paid, of a site that has them
    Then the list of the "books" filters by the standard "paid", none of it named "Неизвестно" in "ru"
    And the list of the "books" filters by the standard "bought", none of it named "Неизвестно" in "ru"

  Scenario: A card's "18+" is the site's flag, and the age ratings the work may have are read of it
    When the extension sends the page "https://author.today/work/genre/fantasy" saved as "source-author-today/pages/genre-fantasy.html"
    Then the site of the work "661269" of "author.today" says its "adult" are "нет"
    And the site of the work "661269" of "author.today" says its "age-rating-site" are "G, PG-13, R"
    And the site of the work "657555" of "author.today" says its "adult" are "да"
    And the site of the work "657555" of "author.today" says its "age-rating-site" are "NC-17, NC-21"

  Scenario: The menu of an author's page counts the author's works
    When the extension sends the page "https://author.today/u/denratmanov/series" saved as "source-author-today/pages/user-series.html"
    Then the page "https://author.today/u/denratmanov" counts the author's works "author 49" as the site said
