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
