Feature: The models fitted again of what changes by no word of the user's, at a hundredth of what they learnt of
  What changes the models of the fields and of the grades learn from by no word of the user's — a chapter of a work the
  user rated, its texts' or its sets' vectors — is counted beside the model, and the model fitted again once the
  changes are a hundredth of the works it learnt of, the count let go then (owner, 2026-11-24: a chapter of a rated
  work read fitted every model again, and every work's fields and expectation were made anew from the first); the
  user's word fits them at once.

  Scenario: A chapter of a rated work is counted, the models of the fields fitted at a hundredth of their works
    Given the site "site" has the works:
      | work | title              | tags  |
      | ac1  | The lantern keeper | space |
      | ac2  | The quiet harbour  | space |
    And the user grades the work "ac1" of "site" 4
    And the background has run
    And the models of the fields of "site" learnt of 1000 works
    When a chapter of the work "ac1" of "site" changes 9 times
    And a chapter of the work "ac2" of "site" changes 1 time
    Then the models of the fields of "site" are not to be fitted, 9 changes counted
    When a chapter of the work "ac1" of "site" changes 1 time
    Then the models of the fields of "site" are to be fitted
    When the background has run
    Then the models of the fields of "site" count no change

  Scenario: The sets' vectors are counted beside the model of the grades, learnt at a hundredth of its grades
    Given the site "site" has the works:
      | work | title         | tags  |
      | ac3  | The salt road | space |
    And the user grades the work "ac3" of "site" 5
    And the background has run
    And the model of the grades of the works of "site" learnt of 1000 grades
    When the vectors of 9 sets of the works of "site" change
    Then the model of the grades of the works of "site" is not to be fitted
    When the vectors of 1 sets of the works of "site" change
    Then the model of the grades of the works of "site" is to be fitted
    When the background has run
    Then the model of the grades of the works of "site" counts no change

  Scenario: The user's answer fits the models of the fields and of the grades at once
    Given the site "site" has the works:
      | work | title          | tags  |
      | ac4  | The tide clock | space |
    And the models of the fields of "site" learnt of 1000 works
    And the model of the grades of the works of "site" learnt of 1000 grades
    When the user answers on the works of "site":
      | work | field | value | answer |
      | ac4  | tags  | space | yes    |
    Then the models of the fields of "site" are to be fitted
    And the model of the grades of the works of "site" is to be fitted
    And the background has run
