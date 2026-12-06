Feature: The page of the models, press by press
  The works graded and marked interesting or not, the models of the grades and of interest trained — a work marked by
  nothing shows the chance of its interest —; the scorers compared, of the grades and of interest; the groups weighed
  and the parts' worth measured, each in the queue and told once done; a scorer chosen, of the grades and of interest,
  an unknown one refused, as the model of an unknown type; a facet's method chosen and its model searched anew, an
  unknown method refused.

  Scenario: The models are trained, compared, weighed and chosen on the user's presses
    Given the site "alpha" has 12 works "mp", by turns of the land graded 2 and not interesting and of the sea graded 5 and interesting
    And the site "alpha" has the works:
      | work | title    | tags      |
      | mpx  | Unmarked | sea,ships |
    When the user has the model of the grades of "books" fitted
    Then the model of "books" is trained, the scorer "pairwise-logistic" among its scorers
    And the card of the work "mpx" of "alpha" shows the grade expected and the chance of its interest
    And the works of "books" by surprise are listed
    And the works of "books" of the age ratings "g" to "r" are listed
    When the user compares the scorers of the grades and of interest of "books"
    # Every scorer of the build, each a plugin of its own
    Then every scorer "pairwise-logistic, boosted-trees, factorization-machine, kernel-arccos, knn-cosine" was measured, of the grades and of interest of "books"
    And the page of the models of "books" lists the model of the grades trained, with the settings it tried
    When the user has the parts of the input of "books" weighed by the best
    And the user has the worth of every part of the input of "books" measured
    Then the weighing of the parts of "books" and their worth are shown
    When the user chooses the scorer "pairwise-logistic" of the grades of "books"
    Then choosing the scorer "nope" of the grades of "books" is refused
    And the model of "books" is trained, the scorer "pairwise-logistic" among its scorers
    And asking the model of "nothing" is refused: no such type
    When the user chooses the scorer "pairwise-logistic" of interest of "books"
    Then choosing the scorer "nope" of interest of "books" is refused
    And choosing a scorer of interest of "nothing" is refused: no such type
    When the user chooses the method "naive-bayes-1" of the field "tags" of "alpha", its model searched anew
    Then choosing the method "nope" of the field "tags" of "alpha" is refused: no such method
    And searching anew the model of the field "tags" of "nowhere" of "books" is refused: no such source
    And the user takes back the grades and the marks of interest of the 12 works "mp" of "alpha"
