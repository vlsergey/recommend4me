Feature: What a start does of what the last run left
  Every start copies the user's own data before anything opens the databases; the copies are zipped once the
  application is ready, by the background — a copy a stop left unzipped too. Ready, the application reads again the
  pages it kept that a way of reading other than the one of their day read, and drops the vectors of the short texts, of
  the values' names and of the reviews an encoder no longer in use made: nothing is done for the start itself, only what the data say.

  Scenario: A copy of the user's data a stop left unzipped is zipped once the application is ready
    Given a copy of the user's data a stop left unzipped
    When the application starts again
    Then the copy is zipped among the backups, its plain copy gone

  Scenario: The pages kept are read again by the way of reading the site has now
    When the extension sends the works of "alpha":
      | work | pictures |
      | ps1  |          |
    Then the work "ps1" of "alpha" shows:
      | title | A tale of ps1 |
    Given the site "alpha" of the tests reads its pages in another way since they were kept
    When the application starts again
    Then the work "ps1" of "alpha" shows:
      | title | A TALE OF PS1 |

  Scenario: The vectors an encoder no longer in use made are dropped, those of the encoder in use kept
    When the statement "INSERT INTO phrase_vector (text_key, encoder, vec) VALUES (-9001, 'retired', X'00'), (-9002, 'words', X'00')" is run on "ownsite/source"
    And the statement "INSERT INTO facet_value_vector (facet, value_key, encoder, name_hash, vec) VALUES ('retiring', 'a', 'xenial', 'h', X'00'), ('retiring', 'b', 'words', 'h', X'00')" is run on "ownsite/source"
    And the application starts again
    Then the query "SELECT LISTAGG(encoder) FROM phrase_vector WHERE text_key IN (-9001, -9002)" of "ownsite/source" answers "words"
    And the query "SELECT LISTAGG(value_key) FROM facet_value_vector WHERE facet = 'retiring'" of "ownsite/source" answers "b"
    When the statement "DELETE FROM phrase_vector WHERE text_key = -9002" is run on "ownsite/source"
    And the statement "DELETE FROM facet_value_vector WHERE facet = 'retiring'" is run on "ownsite/source"

  Scenario: The vectors of the reviews an encoder no longer in use made are dropped
    Given the extension sends the page "https://author.today/work/216859" saved as "source-author-today/pages/work-216859.html"
    And the extension sends the page "https://author.today/work/216859/reviews" saved as "source-author-today/pages/work-216859-reviews.html"
    And the reviews of the work "216859" of "author.today" have vectors of the encoder "retired"
    When the application starts again
    Then the reviews of the work "216859" of "author.today" have no vector of the encoder "retired"
