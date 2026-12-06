Feature: A work removed from the library, with everything of it in every database
  The databases are several, and no transaction spans them: the work is kept in the queue as its removal begins and
  done there once removed, the rows of the other databases going first and the site's item last. A removal a stop cut
  short is finished as the application starts again: one that found the item still there is done again whole, one
  whose item went has the rest of it removed. Of the content type of two sites ("penned"), and a work of author.today
  with its reviews.

  Scenario: A work removed is gone with its work, nothing of it left to the queue
    Given the extension sends the works of "penneda":
      | work |
      | rm0  |
    When the user removes the work "rm0" of "penneda"
    And the background has run
    Then the work "rm0" of "penneda" is gone from the library
    And nothing of the work "rm0" of "penneda" is left, the queue keeping no removal

  Scenario: Removals a stop cut short are finished as the application starts again
    Given the extension sends the works of "penneda":
      | work |
      | rm1  |
      | rm2  |
    And the application stopped while removing the work "rm1" of "penneda", before anything of it went
    And the application stopped while removing the work "rm2" of "penneda", once its item went
    When the application starts again
    Then the work "rm1" of "penneda" is gone from the library
    And nothing of the work "rm1" of "penneda" is left, the queue keeping no removal
    And the work "rm2" of "penneda" is gone from the library
    And nothing of the work "rm2" of "penneda" is left, the queue keeping no removal

  Scenario: A work removed takes its reviews and their vectors with it
    Given the extension sends the page "https://author.today/work/216859" saved as "source-author-today/pages/work-216859.html"
    And the extension sends the page "https://author.today/work/216859/reviews" saved as "source-author-today/pages/work-216859-reviews.html"
    And the reviews of the work "216859" of "author.today" have vectors of the encoder "removed"
    When the user removes the work "216859" of "author.today"
    And the background has run
    Then the work "216859" of "author.today" is gone from the library
    And nothing of the work "216859" of "author.today" is left, the queue keeping no removal
    And the reviews of the work "216859" of "author.today" are gone with their vectors
