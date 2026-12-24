@ci
Feature: The models fitted again of what changes by no word of the user's, at a hundredth of what they learnt of
  What changes the models of the fields and of the grades learn from by no word of the user's — a chapter of a work the
  user rated, its texts' or its sets' vectors, its manner — is counted beside the model, and the model fitted again once the
  changes are a hundredth of the works it learnt of, the count let go then (owner, 2026-11-24: a chapter of a rated
  work read fitted every model again, and every work's fields and expectation were made anew from the first); the
  user's word fits them at once. The page of the models tells every model's count and the count that fits it again.

  Scenario: A chapter of a rated work is counted, the models of the fields fitted at a hundredth of their works
    Given the site "site" has the works:
      | work | title              | tags  |
      | ac1  | The lantern keeper | space |
      | ac2  | The quiet harbour  | space |
    And the user grades the work "ac1" of "site" 4
    And the background has run
    When by no word of the user's the chapters of the work "ac1" of "site" change till the model "the fields of site" of "books" lacks one change to be fitted again
    Then the models of "books" are:
      | model              | to be fitted | changes counted |
      | the fields of site | no           | noted           |
    # A chapter of a work the user neither rated nor answered on: not counted
    When by no word of the user's the chapters of the work "ac2" of "site" change 1 time
    Then the models of "books" are:
      | model              | to be fitted | changes counted |
      | the fields of site | no           | as before       |
    When by no word of the user's the chapters of the work "ac1" of "site" change 1 time
    Then the models of "books" are:
      | model              | to be fitted |
      | the fields of site | yes          |
    When the background has run
    Then the models of "books" are:
      | model              | changes counted |
      | the fields of site | 0               |

  Scenario: A rated work's chapter changes its manner, counted beside the model of the grades, the text of its chapters moving its grade in no way
    Given the site "site" has the works:
      | work | title            | tags  |
      | ac3  | The salt road    | space |
      | ac5  | The iron bridge  | space |
      | ac6  | The amber garden | space |
    And the user grades the work "ac3" of "site" 5
    And the user grades the work "ac5" of "site" 1
    And the user grades the work "ac6" of "site" 3
    And the background has run
    And the models of "books" are:
      | model  | fitted | fitted at | changes counted |
      | grades | yes    | noted     | noted           |
    When by no word of the user's the chapters of the work "ac3" of "site" change 1 time
    And the background has run
    Then the models of "books" are:
      | model  | the change of the work's inputs |
      | grades | counted, or fitted again        |
    And the expectation of the work "ac3" of "site" is moved by nothing of the text of its chapters

  Scenario: The user's answer trains only fields until the work has a grade or explicit interest
    Given the site "site" has the works:
      | work | title          | tags  |
      | ac4  | The tide clock | space |
    And the background has run
    When the user answers on the works of "site":
      | work | field | value | answer |
      | ac4  | tags  | space | yes    |
    Then the models of "books" are:
      | model              | to be fitted |
      | the fields of site | yes          |
      | grades             | no           |
    And the background has run
    When the user grades the work "ac4" of "site" 4
    And the background has run
    And the user answers on the works of "site":
      | work | field | value | answer |
      | ac4  | tags  | space | no     |
    Then the models of "books" are:
      | model              | to be fitted |
      | the fields of site | yes          |
      | grades             | yes          |
    And the background has run
