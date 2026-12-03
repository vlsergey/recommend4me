Feature: What a start does of what the last run left
  Every start copies the user's own data before anything opens the databases; the copies are zipped once the
  application is ready, by the background — a copy a stop left unzipped too. Ready, the application reads again the
  pages it kept that a way of reading other than the one of their day read: nothing is done for the start itself, only
  what the data say.

  Scenario: A copy of the user's data a stop left unzipped is zipped once the application is ready
    Given a copy of the user's data a stop left unzipped
    When the application starts again
    Then the copy is zipped among the backups, its plain copy gone

  Scenario: The pages kept are read again by the way of reading the site has now
    When the extension sends the page of the work "ps1" of "alpha" with the pictures ""
    Then the work "ps1" of "alpha" is titled "A tale of ps1"
    Given the site "alpha" of the tests reads its pages in another way since they were kept
    When the application starts again
    Then the work "ps1" of "alpha" is titled "A TALE OF PS1"
