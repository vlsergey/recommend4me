Feature: The stages of the tasks over the works do again what changed of the data they read
  The stages of the tasks over the works do again the works whose data they read changed, and only them: a mark of
  interest — read by the expectations alone — leaves the vectors, the fields and the search of its work as they were;
  an answer has the vectors of its work done again, of no other work. A work's document holds its texts and the vector
  of its title, made anew of a title changed; an index marked current as of nought is compared whole, every stage of
  its works kept; a stage of no mark yet does, after a start, every work it never did, however old its data.

  Scenario: A stage does again the works whose data it reads changed, and no other
    Given the site "site" has the work "ws1" titled "The first lantern" of the tags "space"
    And the site "site" has the work "ws2" titled "The second lantern" of the tags "space"
    Then the stage VECTORS did the work "ws1" of "site"
    And where the stages stand of the work "ws1" of "site" is noted
    # A mark of interest: none of the vectors, the fields, the search reads it
    When the user marks the work "ws1" of "site" interesting
    And the background has run
    Then the stages "VECTORS, FIELDS, TEXTS" of the work "ws1" of "site" stand as noted
    And where the stages stand of the work "ws2" of "site" is noted
    # An answer: the vectors read it, of its work alone. Of the other work, what reads neither a model nor the search of
    # the tests: the answer refits the models of the fields, whose works are all done again after them, and the search
    # of the tests keeps nothing — made anew whole every time
    When the user says the work "ws2" of "site" has the "tags" "lighthouse"
    Then the stage VECTORS did the work "ws2" of "site" again since noted
    And the stages "VECTORS" of the work "ws1" of "site" stand as noted

  Scenario: A work's document holds its texts and the vector of its title, and the vectors made anew of a text changed
    Given the site "site" has the work "wt1" titled "The third lantern" of the tags "space"
    Then the document of the work "wt1" of "site" holds the vector of its title and its annotation "A tale"
    # The title changed: the document holds the vector made of the new one
    When the site "site" has the work "wt1" titled "The lantern of the far north" of the tags "space"
    Then the document of the work "wt1" of "site" holds the vector of its new title

  Scenario: An index marked current as of nought is compared whole, every stage of its works kept
    Given the site "site" has the work "wz1" titled "The fourth lantern" of the tags "space"
    And where the stages stand of the work "wz1" of "site" is noted
    When the index of the list of "books" is marked current as of nought and planned at a start
    # Of the stages of no model: the fields, the expectations and the search are done again as a model of the shared
    # application is fitted by the scenarios before, whatever the index
    Then the stages "VECTORS, WINDOWS, CAST, SETS" of the work "wz1" of "site" stand as noted
    And the index of the list of "books" was written again of the site "site"

  Scenario: A stage of no mark yet does, after a start, every work it never did, however old its data
    Given the site "site" has the work "wm1" titled "The fifth lantern" of the tags "space"
    And the stage VECTORS never did the work "wm1" of "site", keeping no mark of its site
    When the application starts again
    And the texts' vectors of "books" are encoded
    Then the stage VECTORS did the work "wm1" of "site"
