Feature: The stages of the tasks over the works do again what changed of the data they read
  The stages of the tasks over the works do again the works whose data they read changed, and only them: a mark of
  interest — read by the expectations alone — leaves the vectors, the fields and the search of its work as they were;
  an answer has the vectors of its work done again, of no other work. A work's document holds its texts and the vector
  of its title, made anew of a title changed; an index marked current as of nought is compared whole, every stage of
  its works kept; a stage of no mark yet does, after a start, every work it never did, however old its data.

  Scenario: A stage does again the works whose data it reads changed, and no other
    Given the site "site" has the works:
      | work | title              | tags  |
      | ws1  | The first lantern  | space |
      | ws2  | The second lantern | space |
    Then the stages of the works of "site" stand:
      | work | vectors |
      | ws1  | done    |
    # A mark of interest: none of the vectors, the fields, the search reads it
    When the user marks the work "ws1" of "site" interesting
    And the background has run
    Then the stages of the works of "site" stand:
      | work | vectors   | fields    | texts     |
      | ws1  | as before | as before | as before |
      | ws2  | any       | any       | any       |
    # An answer: the vectors read it, of its work alone. Of the other work, what reads neither a model nor the search of
    # the tests: the answer refits the models of the fields, whose works are all done again after them, and the search
    # of the tests keeps nothing — made anew whole every time
    When the user answers on the works of "site":
      | work | field | value      | answer |
      | ws2  | tags  | lighthouse | yes    |
    And the background has run
    Then the stages of the works of "site" stand:
      | work | vectors   |
      | ws1  | as before |
      | ws2  | again     |

  Scenario: A work's document holds its texts and the vector of its title, and the vectors made anew of a text changed
    Given the site "site" has the works:
      | work | title             | tags  | annotation |
      | wt1  | The third lantern | space | A tale     |
    Then the list's document of the work "wt1" of "site" holds:
      | title      | a vector |
      | annotation | A tale   |
    # The title changed: the document holds the vector made of the new one
    When the site "site" has the works:
      | work | title                        | tags  | annotation |
      | wt1  | The lantern of the far north | space | A tale     |
    Then the list's document of the work "wt1" of "site" holds:
      | title | a vector made anew |

  Scenario: An index marked current as of nought is compared whole, every stage of its works kept
    Given the site "site" has the works:
      | work | title              | tags  |
      | wz1  | The fourth lantern | space |
    Then the stages of the works of "site" stand:
      | work | vectors | windows | cast | sets |
      | wz1  | done    | any     | any  | any  |
    And the index of the list of "books", marked current as of nought and planned at a start, is written again of the site "site"
    # Of the stages of no model: the fields, the expectations and the search are done again as a model of the shared
    # application is fitted by the scenarios before, whatever the index
    Then the stages of the works of "site" stand:
      | work | vectors   | windows   | cast      | sets      |
      | wz1  | as before | as before | as before | as before |

  Scenario: A stage of no mark yet does, after a start, every work it never did, however old its data
    Given the site "site" has the works:
      | work | title             | tags  |
      | wm1  | The fifth lantern | space |
    And the stage VECTORS never did the work "wm1" of "site", keeping no mark of its site
    When the application starts again
    And the texts' vectors of "books" are encoded
    Then the stages of the works of "site" stand:
      | work | vectors |
      | wm1  | done    |
