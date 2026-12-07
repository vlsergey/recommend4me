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
    And the models of "books" have learnt of:
      | model              | works |
      | the fields of site | 1000  |
    When by no word of the user's the works of "site" change:
      | change    | work | times |
      | a chapter | ac1  | 9     |
      | a chapter | ac2  | 1     |
    Then the models of "books" are:
      | model              | to be fitted | changes counted |
      | the fields of site | no           | 9               |
    When by no word of the user's the works of "site" change:
      | change    | work | times |
      | a chapter | ac1  | 1     |
    Then the models of "books" are:
      | model              | to be fitted |
      | the fields of site | yes          |
    When the background has run
    Then the models of "books" are:
      | model              | changes counted |
      | the fields of site | 0               |

  Scenario: The sets' vectors are counted beside the model of the grades, learnt at a hundredth of its grades
    Given the site "site" has the works:
      | work | title         | tags  |
      | ac3  | The salt road | space |
    And the user grades the work "ac3" of "site" 5
    And the background has run
    And the models of "books" have learnt of:
      | model  | works |
      | grades | 1000  |
    When by no word of the user's the works of "site" change:
      | change                    | times |
      | the vectors of their sets | 9     |
    Then the models of "books" are:
      | model  | to be fitted |
      | grades | no           |
    When by no word of the user's the works of "site" change:
      | change                    | times |
      | the vectors of their sets | 1     |
    Then the models of "books" are:
      | model  | to be fitted |
      | grades | yes          |
    When the background has run
    Then the models of "books" are:
      | model  | changes counted |
      | grades | 0               |

  Scenario: The user's answer fits the models of the fields and of the grades at once
    Given the site "site" has the works:
      | work | title          | tags  |
      | ac4  | The tide clock | space |
    And the models of "books" have learnt of:
      | model              | works |
      | the fields of site | 1000  |
      | grades             | 1000  |
    When the user answers on the works of "site":
      | work | field | value | answer |
      | ac4  | tags  | space | yes    |
    Then the models of "books" are:
      | model              | to be fitted |
      | the fields of site | yes          |
      | grades             | yes          |
    And the background has run
