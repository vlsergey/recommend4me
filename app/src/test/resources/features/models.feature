Feature: The models of the grades, fitted by the scorer the user chooses
  The model of the grades of a content type is fitted by the scorer the user chooses on the page of the models; of
  fewer graded works than the folds of its measure need, of the setting the scorer says its own. Of the content type of
  its own site ("worded"), no other scenario grading its works.

  Scenario: Of three graded works every scorer fits the model of its own setting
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
    And the user has the model of the grades of "worded" fitted by every scorer
    Then every scorer fitted the model of the grades of its own setting
