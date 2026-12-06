Feature: The training and the expectations of the works apart
  A training reads the graded works alone with the average work kept and scores them; the expectations score every
  work in turns of the queue — the marked and rated, then the others — the highest predicted first, from where the turn
  before left, count the average work along, and begin a pass anew by a new model. The works of a site of their own
  ("predictsite"), of the books.

  Scenario: A training reads the average work kept, the expectations score every work in turns
    Given the site "predictsite" has 6 works of the sea graded 5, as many of the land graded 1 and as many not graded
    When the model of the grades of "books" is trained, the average work kept as it was
    And the expectations of the works of "books" are made in one go
    Then every work the scenario made of "predictsite" is expected
    And the average work of "books" is kept, and noted
    When the model of the grades of "books" is trained of the average work noted given the number "probe"
    Then the model of the grades of "books" reads the number "probe" of the average work
    When the expectations of the works of "books" are made
    Then the average work kept of "books" has no number "probe"
    When the expectations of the works of "books" of "predictsite", forgotten, are made in turns of 7 works, the model of the grades trained again after two turns
    Then every turn of "books" scored more works than the one before, the pass begun anew of the new model by its first portion
    And every work the scenario made of "predictsite" is expected
    And the average work kept of "books" is the one noted
    And the expectations of the works of "books" of "predictsite" not graded are in turns of 7 works as in one go
