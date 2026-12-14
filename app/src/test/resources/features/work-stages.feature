Feature: The stages of the tasks over the works do again what changed of the data they read
  A text a site or the user changes reaches the index of the list and the vectors of its work once the background has
  run, and is used anew: the search finds the work by what it says now — by its words and by meaning —, by what it said
  before no more.

  Scenario: A work's annotation the site changed is found by its new words and by meaning, by its old words no more
    Given the interface is in English
    # Works of other words beside it, enough for the centre of the type's texts to be learnt of, a search by meaning
    # measuring the work against them, whatever else the type has
    And the site "site" has 50 works of each of:
      | work | title      | tags  | annotation                         |
      | wso# | An owl #   | space | Owls nest under the bridge at dusk |
    And the site "site" has the works:
      | work | title             | tags  | annotation                             |
      | ws1  | The first lantern | space | A keeper of quinces counts the harvest |
    Then the search of "books" by "quinces" finds the work "ws1" of "site": by its words
    When the site "site" has the works:
      | work | title             | tags  | annotation                               |
      | ws1  | The first lantern | space | A sailor of brigantines crosses the ocean |
    Then the search of "books" by "brigantines" finds the work "ws1" of "site": by its words
    # By meaning the line is near some work or other: its old word finds it by its words no more
    And the search of "books" by "quinces" finds the work "ws1" of "site": not by its words
    # Of the encoder of the tests, words of the same first five letters are alike by meaning: of no word of the text
    And the search of "books" by "brigantzzz" finds the work "ws1" of "site": by meaning

  Scenario: A work's annotation the user corrected is found by meaning by the user's words
    Given the interface is in English
    And the site "site" has 50 works of each of:
      | work | title      | tags  | annotation                         |
      | wsu# | A heron #  | space | Herons wade along the reedy shore |
    And the site "site" has the works:
      | work | title              | tags  | annotation                             |
      | ws2  | The second lantern | space | A keeper of quinces counts the harvest |
    When the user corrects the work "ws2" of "site":
      | text:annotation | A sailor of brigantines crosses the ocean |
    And the background has run
    # Of the encoder of the tests, words of the same first five letters are alike by meaning
    Then the search of "books" by "brigantzzz" finds the work "ws2" of "site": by meaning
