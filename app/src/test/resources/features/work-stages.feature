Feature: The stages of the tasks over the works do again what changed of the data they read
  A text a site or the user changes reaches the index of the list and the vectors of its work once the background has
  run, and is used anew: the search finds the work by what it says now — by its words and by meaning —, by what it said
  before no more.

  Scenario: A work's annotation the site changed is found by its new words and by meaning, by its old words no more
    Given the interface is in English
    And the site "site" has the works:
      | work | title             | tags  | annotation                            |
      | ws1  | The first lantern | space | A keeper of quinces counts the harvest |
    Then the search of "books" by "quinces" finds the work "ws1" of "site": by its words
    When the site "site" has the works:
      | work | title             | tags  | annotation                               |
      | ws1  | The first lantern | space | A sailor of brigantines crosses the ocean |
    Then the search of "books" by "brigantines" finds the work "ws1" of "site": by its words
    And the search of "books" by "quinces" finds the work "ws1" of "site": no
    # Of the encoder of the tests, words of the same first five letters are alike by meaning: of no word of the text
    And the search of "books" by "brigantzzz" finds the work "ws1" of "site": by meaning
