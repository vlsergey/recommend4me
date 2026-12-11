@ci
Feature: The models of the grades, fitted by the scorer the user chooses
  The model of the grades of a content type is fitted by the scorer the user chooses on the page of the models; of
  fewer graded works than the folds of its measure need, of the setting the scorer says its own. Of the content type of
  its own site ("worded"), no other scenario's grades of its works left after it.

  Scenario Outline: Of three graded works the scorer <scorer> fits the model of its own setting
    Given the work "mg1" by the author "mg-ann" in "en", its text:
      """
      The sea was calm and the ships sailed home.
      """
    And the work "mg2" by the author "mg-bo" in "en", its text:
      """
      The farm lay in the valley, the fields green.
      """
    And the work "mg3" by the author "mg-cy" in "en", its text:
      """
      The ships of the north met the storm at sea.
      """
    When the user grades the work "mg1" of "wordeda" 5
    And the user grades the work "mg2" of "wordeda" 1
    And the user grades the work "mg3" of "wordeda" 4
    And the user presses on the page of the models of "worded":
      | press             | of     | value    |
      | choose the scorer | grades | <scorer> |
    And the user has the model of the grades of "worded" fitted
    Then the models of "worded" are:
      | model  | fitted by | setting |
      | grades | <scorer>  | some    |
    And the user presses on the page of the models of "worded":
      | press             | of     | value             |
      | choose the scorer | grades | pairwise-logistic |
    And the background has run

    # Every scorer of the build, each a plugin of its own
    Examples:
      | scorer                |
      | pairwise-logistic     |
      | boosted-trees         |
      | factorization-machine |
      | kernel-arccos         |
      | knn-cosine            |

  Scenario: Of too few grades a type has no model, and a work graded and marked stands among the graded as marked
    Every prediction of a type of too few grades to learn of is forgotten; the chance of interest of a work the user
    marked is left as the mark says it, the work among the graded. Of the content type of two sites ("penned"), whose
    works are graded 4 alone.
    Given the extension sends the works of "penneda":
      | work |
      | mf1  |
    When the user grades the work "mf1" of "penneda" 4
    And the user marks the work "mf1" of "penneda" interesting
    And the background has run
    Then the graded works of "penned" by interest begin with the work "mf1" of "penneda", of no prediction

  Scenario: A work graded again at a new release is learnt with the grade of the release before
    Given the work "mg4" by the author "mg-dan" in "en", its text:
      """
      The lighthouse keeper watched the ships pass in the night.
      """
    And the work "mg5" by the author "mg-eve" in "en", its text:
      """
      The orchard was full of apples and bees in the autumn.
      """
    And the site "wordeda" gives the work "mg4" at the version "1"
    When the user grades the work "mg4" of "wordeda" 5
    And the site "wordeda" gives the work "mg4" at the version "2"
    And the user grades the work "mg4" of "wordeda" 2
    And the user grades the work "mg5" of "wordeda" 3
    And the user has the model of the grades of "worded" fitted
    Then the work "mg4" of "wordeda" is graded 2, of the version "1" 5
