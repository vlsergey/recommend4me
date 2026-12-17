Feature: The page of the models, press by press
  The works graded and marked of three levels of interest, the models of the grades and of interest trained — a work
  marked by nothing shows where the model places its interest, the neutral placed by the model between the not
  interesting and the interesting —; the scorers compared, of the grades and of interest; the groups weighed
  and the parts' worth measured, each in the queue and told once done; a scorer chosen, of the grades and of interest,
  an unknown one refused, as the model of an unknown type; a facet's method chosen and its model searched anew, an
  unknown method refused.

  Scenario: The models are trained, compared, weighed and chosen on the user's presses
    Given the site "alpha" has 6 works of each of:
      | work | title   | tags       | annotation     |
      | mpl# | Page l# | land,farms | Farms #        |
      | mps# | Page s# | sea,ships  | Ships at sea # |
    And the user grades the works of "alpha":
      | work                               | grade | interest        |
      | mpl1, mpl2, mpl3, mpl4, mpl5, mpl6 | 2     | not interesting |
      | mps1, mps2, mps3, mps4, mps5, mps6 | 5     | interesting     |
    And the site "alpha" has the works:
      | work | title    | tags      |
      | mpx  | Unmarked | sea,ships |
    When the user has the model of the grades of "books" fitted
    # Every scorer of the build, each a plugin of its own
    Then the page of the models of "books" shows:
      | trained | yes                                                                                |
      | scorers | boosted-trees, factorization-machine, kernel-arccos, knn-cosine, pairwise-logistic |
    And the expectation of the work "mpx" of "alpha" shows:
      | grade expected        | some |
      | interest by the model | some |
    And the list of the works of "books" has works:
      | sorted by surprise        |
      | of the age ratings g to r |
    When the user presses on the page of the models of "books":
      | press               | of       |
      | compare the scorers | grades   |
      | compare the scorers | interest |
    And the background has run
    Then the page of the models of "books" shows the comparison of "the scorers of the grades":
      | ended   | yes                                                                                |
      | plugins | boosted-trees, factorization-machine, kernel-arccos, knn-cosine, pairwise-logistic |
    And the page of the models of "books" shows the comparison of "the scorers of interest":
      | ended   | yes                                                                                |
      | plugins | boosted-trees, factorization-machine, kernel-arccos, knn-cosine, pairwise-logistic |
    And the models of "books" are:
      | model  | fitted | settings tried |
      | grades | yes    | some           |
    When the user presses on the page of the models of "books":
      | press           | value       |
      | weigh the parts | by the best |
    And the background has run
    And the user has the worth of every part of the input of "books" measured
    Then the page of the models of "books" shows:
      | parts weighed                | yes |
      | whole model's worth measured | yes |
    When the user presses on the page of the models of "books":
      | press             | of       | value             |
      | choose the scorer | grades   | pairwise-logistic |
      | choose the scorer | interest | pairwise-logistic |
    Then the page of the models of "books" refuses:
      | press             | of       | value | status | words                   |
      | choose the scorer | grades   | nope  | 400    | standard:error.noScorer |
      | choose the scorer | interest | nope  | 400    | standard:error.noScorer |
    And the page of the models of "nothing" refuses:
      | press             | of       | value             | status | words                     |
      | show the model    |          |                   | 404    | standard:error.noSuchType |
      | choose the scorer | interest | pairwise-logistic | 404    | standard:error.noSuchType |
    And the page of the models of "books" shows:
      | trained | yes |
    When the user presses on the page of the models of "books":
      | press                 | of            | value         |
      | choose the method     | tags of alpha | naive-bayes-1 |
      | search the model anew | tags of alpha |               |
    And the background has run
    Then the models of "books" are:
      | model         | fitted by     |
      | tags of alpha | naive-bayes-1 |
    And the page of the models of "books" refuses:
      | press                 | of              | value | status | words                       |
      | choose the method     | tags of alpha   | nope  | 404    | standard:error.noScorer     |
      | search the model anew | tags of nowhere |       | 404    | standard:error.noSuchSource |
    And the user grades the works of "alpha":
      | work                                                                   | grade      | interest   |
      | mpl1, mpl2, mpl3, mpl4, mpl5, mpl6, mps1, mps2, mps3, mps4, mps5, mps6 | taken back | taken back |

  Scenario: The model of interest learns of three levels by pairs, and places the neutral between the other two
    The not interesting are at 0, the interesting at 1, and where the neutral stand the model learns of the works
    marked so (owner, 2026-12-14). The grades go against the marks of interest, so that a neutral placed at either end
    would stand by its prediction among the works of that end.
    Given the site "alpha" has 6 works of each of:
      | work | title    | tags         | annotation     |
      | mih# | Hills h# | hills,goats  | Goats on a hill #  |
      | mir# | River r# | rivers,boats | Boats on a river # |
      | mic# | Cave c#  | caves,bats   | Bats in a cave #   |
    And the user grades the works of "alpha":
      | work                               | grade | interest        |
      | mih1, mih2, mih3, mih4, mih5, mih6 | 5     | not interesting |
      | mir1, mir2, mir3, mir4, mir5, mir6 | 4     | neutral         |
      | mic1, mic2, mic3, mic4, mic5, mic6 | 3     | interesting     |
    When the user has the model of the grades of "books" fitted
    Then the graded works of "books" of "alpha" by interest stand by their marks: "interesting, neutral, not interesting"
    When the user pauses the background works
    And the user grades the works of "alpha":
      | work | interest        |
      | mih1 | interesting     |
      | mic1 | neutral         |
      | mir1 | not interesting |
    And the background has run
    Then the graded works of "books" of "alpha" by interest stand by their marks: "interesting, neutral, not interesting"
    # The default order multiplies the predicted grade by interest. The highly graded hills were all at zero.
    And the list of the works of "alpha" shows:
      | graded | mih1, … |
    When the user lets the background works go on
    And the user grades the works of "alpha":
      | work                                                                                       | grade      | interest   |
      | mih1, mih2, mih3, mih4, mih5, mih6, mir1, mir2, mir3, mir4, mir5, mir6, mic1, mic2, mic3, mic4, mic5, mic6 | taken back | taken back |
