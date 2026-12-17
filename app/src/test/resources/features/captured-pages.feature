@ci
Feature: A site's pages captured become its works, graded, answered on, filtered and sorted
  The whole application with a site of its own ("test", its pages "<id>|<title>|<tags>|<annotation>", its likes and
  the day of January it was updated on the last digit of the work's id): a page the extension sends becomes a work, a
  grade is kept, an answer shows, the list filters and sorts, a search's snippet is judged, two items are one work, a
  work removed is gone with the user's word and made anew when seen again.

  Background:
    Given the extension sends the works of "test":
      | work | title   | tags            | annotation               |
      | w1   | Dragons | fantasy,dragons | A boy finds a dragon egg |
      | w2   | Office  | romance         | A romance at the office  |
      | w3   | Knights | fantasy         | Knights and castles      |

  Scenario: A page of the site becomes its work, a page of another site none
    Then the site of the work "w1" of "test" says:
      | annotation | A boy finds a dragon egg |
    And the extension sending a page of "https://elsewhere.example/" gives no work

  Scenario: The site told by the keys of its words, the words of its namespace its plugin's
    Then the site "test" is told by the keys:
      | field tag        | test:facet.tag          |
      | field universe   | standard:facet.universe |
      | number likes     | test:number.likes       |
      | text annotation  | test:text.annotation    |
    # An id of dotted words ("author.today") is a namespace; a path is not
    And the words of the namespaces are:
      | namespace      | language | words          |
      | test           | en       | facet.tag: Tag |
      | test           | ru       | none           |
      | nobody         | en       | none           |
      | test           | xx       | none           |
      | no.such.plugin | en       | none           |
      | ..             | en       | none           |

  Scenario: The newest updated first, a grade kept and the list's views by it
    Then the list of the works of "test" shows:
      | all                | 3     |
      | updated last first | w3, … |
    When the user grades the work "w1" of "test" 5
    Then the list of the works of "test" shows:
      | graded     | 1 |
      | not graded | 2 |
    When the user takes back the grades of the works "w1" of "test"
    Then the list of the works of "test" shows:
      | graded     | 0 |
      | not graded | 3 |

  Scenario: Grades and interest move works in the list even while the computation queue is paused
    Given the background has run
    When the user pauses the background works
    And the user grades the works of "test":
      | work   | grade | interest        |
      | w1     | 4     | interesting     |
      | w2, w3 |       | not interesting |
    Then the list of the works of "test" shows:
      | graded      | w1     |
      | not graded  | w2, w3 |
      | by interest | w1, …  |
    When the user grades the works of "test":
      | work | grade      | interest        |
      | w1   | taken back | not interesting |
      | w2   |            | interesting     |
    Then the list of the works of "test" shows:
      | graded      | 0     |
      | not graded  | 3     |
      | by interest | w2, … |
    When the user grades the works of "test":
      | work       | interest   |
      | w1, w2, w3 | taken back |
    And the user lets the background works go on
    And the background has run

  Scenario: The site's tags its word, the list filtered by them, sorted by a number and limited to its range
    Then saying the work "w2" of "test" has the "tag" "fantasy" is refused: the site's field "test:facet.tag"
    # Showing a value alone hides every other, though the value itself is hidden
    And the list of the works of "test" shows:
      | hiding test.tag romance          | 2      |
      | hiding test.tag fantasy, dragons | w2     |
      | showing test.tag dragons alone   | w1     |
      | showing no test.tag              | 0      |
      | by test.likes                    | w3, …  |
      | of test.likes=2..3               | w2, w3 |
      | of test.likes=..2                | w1, w2 |
      | of test.likes=3..                | w3     |
    # A number no source has limits nothing; a range not understood is refused
      | of other.parts=1..1              | 3       |
      | of test.likes=a..2               | refused |
    # The site's filter and number, and the kind, the universe, the characters, the pairings, the tags, the language
    # and the age rating the application gives every book
    And the list of "books" filters, among others, by:
      | filter               | kind   | values                    |
      | test.tag             |        |                           |
      | test.likes           | number |                           |
      | kind                 |        |                           |
      | universe             |        |                           |
      | characters           |        |                           |
      | secondary-characters |        |                           |
      | pairings             |        |                           |
      | tags                 |        |                           |
      | languages            |        |                           |
      | age-rating           | scale  | g, pg-13, r, nc-17, nc-21 |

  Scenario: The values of the site's tags a page at a time, found by a piece of their names
    Then the filter "test.tag" of the list of "books" offers:
      | from | count | typed | also asked | values           | of | asked told |
      | 0    | 1     |       |            | fantasy          | 3  |            |
      | 1    | 2     |       |            | dragons, romance | 3  |            |
      |      |       | drag  | romance    | dragons (1)      | 1  | romance    |
    And the field "tag" of the works of "test" offers to add:
      | typed | begins with | is          |
      |       | fantasy     |             |
      | drag  |             | dragons (1) |

  Scenario: The user's word on a snippet a search showed, learnt as every model is
    When the user judges the snippet "A snippet of w1" of the work "w1" of "test" shown for "  Dragons ": fits
    And the user judges the snippet "Another snippet of w1" of the work "w1" of "test" shown for "dragons": not
    And the user judges the snippet "A snippet of w2" of the work "w2" of "test" shown for "dragons": not
    And the user judges the snippet "A snippet of none" of a work "test" has not, shown for "dragons": partly
    And the user judges the snippet "A snippet of w3" of the work "w3" of "test" shown for "knights": fits
    And the user judges the snippet "A snippet of w3" of the work "w3" of "test" shown for "knights": nothing
    And the background has run
    Then the search of "books" is told judged of the line "dragons" alone: 1 relevant, 1 partly, 2 not
    And the search of "books" is a model learnt of 1 line on the page of the models, not stale
    When the user judges the snippet "A snippet of w2" of the work "w2" of "test" shown for "dragons": partly
    Then the search of "books" is a stale model on the page of the models
    When the background has run
    Then the search of "books" is a model not stale on the page of the models

  Scenario: The list counts and pages site items before showing one card per work
    # w3 sorts first, w2 has more text and represents the work even on a page containing only w3.
    When the user links the work "w2" of "test" to the work "w3" of "test"
    Then the list of "test" by last update, limit 2, gives these pages:
      | cards | next |
      | w2    | 2    |
      | w1    |      |
    And the list of "test" by last update, limit 1, gives these pages:
      | cards | next |
      | w2    | 1    |
      | w2    | 2    |
      | w1    |      |
    And the list of the works of "test" shows:
      | all                            | 3      |
      | showing test.tag fantasy alone | 2      |
      | showing test.tag fantasy alone | w3, w1 |
      | of test.likes=2..3             | 2      |
    When the user unlinks the work "w2" of "test" from the work "w3" of "test"

  Scenario: Two items linked are one work: a grade, a mark of interest and an answer of either are of both
    When the user links the work "w2" of "test" to the work "w3" of "test"
    And the background has run
    And the user pauses the background works
    And the user grades the work "w2" of "test" 3
    Then the work "w3" of "test" shows:
      | grade | 3 |
    And the list of the works of "test" shows:
      | graded     | 2  |
      | not graded | w1 |
    # Taken back of one, taken back of both
    When the user takes back the grades of the works "w3" of "test"
    Then the work "w2" of "test" shows:
      | grade | none |
    And the list of the works of "test" shows:
      | graded | 0 |
    When the user lets the background works go on
    # The link taken back leaves both their grades; graded after, each is its own
    When the user grades the work "w3" of "test" 4
    Then the work "w2" of "test" shows:
      | grade | 4 |
    When the user unlinks the work "w2" of "test" from the work "w3" of "test"
    Then the work "w2" of "test" shows:
      | grade | 4 |
    And the work "w3" of "test" shows:
      | grade | 4 |
    When the user grades the work "w2" of "test" 2
    Then the work "w3" of "test" shows:
      | grade | 4 |
    When the user takes back the grades of the works "w2, w3" of "test"
    # Interesting or not, apart from the grade: one mark a work, taken back of both
    And the user marks the work "w3" of "test" interesting
    And the user links the work "w2" of "test" to the work "w3" of "test"
    Then the work "w2" of "test" shows:
      | interest | interesting |
    When the user marks the work "w2" of "test" not interesting
    Then the work "w3" of "test" shows:
      | interest | not interesting |
    When the user takes back the mark of interest of the work "w3" of "test"
    Then the work "w2" of "test" shows:
      | interest | none |
    # An answer is of the work: seen through either item, kept by both when the work is parted
    When the user answers on the works of "test":
      | work | field | value | answer |
      | w2   | tags  | magic | yes    |
    And the background has run
    Then the user's one word on the "tags" of the work "w3" of "test" is that it has "magic"
    When the user unlinks the work "w2" of "test" from the work "w3" of "test"
    Then the user's one word on the "tags" of the work "w2" of "test" is that it has "magic"
    And the user's one word on the "tags" of the work "w3" of "test" is that it has "magic"
    When the user answers on the works of "test":
      | work | field | value | answer     |
      | w2   | tags  | magic | taken back |
      | w3   | tags  | magic | taken back |
    Then the user said nothing of the "tags" of the work "w2" of "test"
    And the user said nothing of the "tags" of the work "w3" of "test"

  Scenario: Removed from the library with its grade and the user's answers; seen again, made anew
    When the user grades the work "w1" of "test" 5
    And the user marks the work "w1" of "test" interesting
    And the user answers on the works of "test":
      | work | field | value | answer |
      | w1   | tags  | magic | yes    |
    And the background has run
    And the user removes the work "w1" of "test"
    # Removed by the work of the queue, of the journal
    And the background has run
    Then the work "w1" of "test" is gone from the library
    And the list of the works of "test" shows:
      | graded | 0      |
      | all    | w2, w3 |
    # Seen on the site again - removed by mistake - it is made anew, as a work never seen
    When the extension sends the works of "test":
      | work | title   | tags            | annotation               |
      | w1   | Dragons | fantasy,dragons | A boy finds a dragon egg |
    Then the work "w1" of "test" shows:
      | grade    | none |
      | interest | none |
    And the work "w1" of "test" shows no answer of the user's
    # The newest in the application first: the work seen anew, however long ago it was updated on the site
    And the list of the works of "test" shows:
      | all                | 3     |
      | added last first   | w1, … |
      | updated last first | w3, … |
