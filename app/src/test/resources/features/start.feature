Feature: What a start does of what the last run left
  Every start copies the user's own data before anything opens the databases; the copies are zipped once the
  application is ready, by the background — a copy a stop left unzipped too. Ready, the application reads again the
  pages it kept that a way of reading other than the one of their day read, and has the background drop the vectors of
  the short texts, of the values' names and of the reviews an encoder no longer in use made — an update of the plugins
  put another in its place: nothing is done for the start itself, only what the data say.

  Scenario: A copy of the user's data a stop left unzipped is zipped once the application is ready
    Given a copy of the user's data a stop left unzipped
    When the application starts again
    Then the copy is zipped among the backups, its plain copy gone

  Scenario: The vectors an encoder no longer in use made are dropped by a work of the background
    Given the extension sends the page "https://author.today/work/216859" saved as "source-author-today/pages/work-216859.html"
    And the extension sends the page "https://author.today/work/216859/reviews" saved as "source-author-today/pages/work-216859-reviews.html"
    And an encoder of the texts no longer in use left its vectors of the short texts and the values' names of "ownsite"
    And an encoder of the texts no longer in use left its vectors of the reviews of the work "216859" of "author.today"
    When the application starts again
    Then the page of the background works shows:
      | work                    | site         | state |
      | dropOtherEncoderVectors | ownsite      | done  |
      | dropOtherEncoderVectors | author.today | done  |
