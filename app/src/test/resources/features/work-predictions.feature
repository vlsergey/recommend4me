Feature: The training and the expectations of the works apart
  A training reads the graded works alone with the average work kept and scores them; the expectations score every
  work in turns of the queue — the marked and rated, then the others — the highest predicted first, from where the turn
  before left, count the average work along, and begin a pass anew by a new model. The works of a site of their own
  ("predictsite"), of the books.

  Scenario: A training reads the average work kept, the expectations score every work in turns
    Given the site "predictsite" has 6 works of each of:
      | work  | title    | tags       | annotation                                  |
      | sea#  | Sails #  | sea,ships  | Ships sail the sea to distant harbours #    |
      | land# | Fields # | land,farms | Farmers plough the fields by the river #    |
      | road# | Roads #  | land,sea   | A road runs from the farms to the harbour # |
    And the user grades the works "sea1, sea2, sea3, sea4, sea5, sea6" of "predictsite" 5
    And the user grades the works "land1, land2, land3, land4, land5, land6" of "predictsite" 1
    And the background has run
    When the queue of "books" does:
      | train the model of the grades |
    Then the expectations of "books" are:
      | the average work kept | as before the training |
    When the queue of "books" does:
      | make the expectations in one go                                           |
      | train the model of the grades, the average work given a number of its own |
    Then the expectations of "books" are:
      | works expected of predictsite           | every one |
      | its number of its own read by the model | yes       |
    When the queue of "books" does:
      | make the expectations |
    Then the expectations of "books" are:
      | its number of its own kept | no |
    When the expectations of the works of "books" of "predictsite", forgotten, are made in turns of 7 works, the model of the grades trained again after two turns
    Then the expectations of "books" are:
      | the turns                                      | each scoring more than the one before, begun anew by the new model |
      | works expected of predictsite                  | every one                                                          |
      | the average work kept                          | as noted before its number of its own                              |
      | not graded of predictsite, in turns of 7 works | as in one go                                                       |
