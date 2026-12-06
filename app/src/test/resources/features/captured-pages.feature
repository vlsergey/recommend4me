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
    Then the text of the work "w1" of "test" is "A boy finds a dragon egg"
    And the extension sending a page of "https://elsewhere.example/" gives no work

  Scenario: The site told by the keys of its words, the words of its namespace its plugin's
    Then the field "tag" of "test" is told by the key "test:facet.tag"
    And the field "universe" of "test" is told by the key "standard:facet.universe"
    And the number of "test" is told by the key "test:number.likes", its text by "test:text.annotation"
    And the words of "test" in "en" are its plugin's file, wording "facet.tag" as "Tag"
    And there are no words of "test" in "ru"
    And there are no words of "nobody" in "en"
    And there are no words of "test" in "xx"
    # An id of dotted words ("author.today") is a namespace; a path is not
    And there are no words of "no.such.plugin" in "en"
    And there are no words of ".." in "en"

  Scenario: The newest updated first, a grade kept and the list's views by it
    Then the works of "test" are 3
    And the works of "test" updated last first begin with "w3"
    When the user grades the work "w1" of "test" 5
    Then of the works of "test" 1 graded and 2 not
    When the user takes back the grades of the works "w1" of "test"
    Then of the works of "test" 0 graded and 3 not

  Scenario: The site's tags its word, the list filtered by them, sorted by a number and limited to its range
    Then saying the work "w2" of "test" has the "tag" "fantasy" is refused: the site's field "test:facet.tag"
    And the works of "test" hiding the "test.tag" "romance" are 2
    And the works of "test" hiding the "test.tag" "fantasy, dragons" are "w2"
    And the works of "test" showing the "test.tag" "dragons" alone, though hidden, are "w1"
    And no work of "test" is shown of no "test.tag" shown
    And the works of "test" by the number "test.likes" begin with "w3"
    And the numbers "books" is filtered by include "test.likes"
    And the works of "test" of the range "test.likes=2..3" are "w2, w3"
    And the works of "test" of the range "test.likes=..2" are "w1, w2"
    And the works of "test" of the range "test.likes=3.." are "w3"
    # A number no source has limits nothing; a range not understood is refused
    And the works of "test" of the range "other.parts=1..1" are 3
    And the range "test.likes=a..2" of the works of "test" is refused
    # The site's filter, and the kind, the universe, the characters, the pairings, the tags, the language and the
    # age rating the application gives every book
    And the filters of "books" include "test.tag, kind, universe, characters, secondary-characters, pairings, tags, languages, age-rating"
    And the filter "age-rating" of "books" is a scale of "g, pg-13, r, nc-17, nc-21"

  Scenario: The values of the site's tags a page at a time, found by a piece of their names
    Then the values of the filter "test.tag" of "books" from 0, 1 of them, are "fantasy" of 3
    And the values of the filter "test.tag" of "books" from 1, 2 of them, are "dragons, romance" of 3
    And the values of the filter "test.tag" of "books" found by "drag", "romance" asked besides, are "dragons" of 1 work, "romance" told asked
    And the values of the field "tag" of "test" to add begin with "fantasy"
    And the values of the field "tag" of "test" to add found by "drag" are "dragons" of 1 work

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

  Scenario: Two items linked are one work: a grade, a mark of interest and an answer of either are of both
    When the user links the work "w2" of "test" to the work "w3" of "test"
    And the user grades the work "w2" of "test" 3
    Then the work "w3" of "test" shows:
      | grade | 3 |
    And the graded works of "test" are 1
    # Taken back of one, taken back of both
    When the user takes back the grades of the works "w3" of "test"
    Then the work "w2" of "test" shows:
      | grade | none |
    And the graded works of "test" are 0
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
      | interest | yes |
    When the user marks the work "w2" of "test" not interesting
    Then the work "w3" of "test" shows:
      | interest | no |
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
    Then the work "w1" of "test" removed is none, removing it again refused
    And the graded works of "test" are 0
    And the works of "test" are "w2, w3"
    # Seen on the site again - removed by mistake - it is made anew, as a work never seen
    When the extension sends the works of "test":
      | work | title   | tags            | annotation               |
      | w1   | Dragons | fantasy,dragons | A boy finds a dragon egg |
    Then the work "w1" of "test" shows:
      | grade    | none |
      | interest | none |
    And the work "w1" of "test" is shown answered on of no field
    And the works of "test" are 3
    # The newest in the application first: the work seen anew, however long ago it was updated on the site
    And the works of "test" added last first begin with "w1"
    And the works of "test" updated last first begin with "w3"
