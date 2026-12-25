Feature: The expectations of the works
  A training of the model of the grades reads the graded works; the expectations of every work are made after it in
  turns of the queue — those made longest ago first, the marked and rated told apart from no others —, and made anew by
  every new model. The list shows a work's expectation as soon as the background has made it, and the page of the
  background works as of when the expectations of every work are current. The works of a site of their own
  ("predictsite"), of the books.

  Scenario: The model of the grades fitted, every work shows its expectation, made anew by the next model, the page of the background works telling as of when the expectations are current
    Given the site "predictsite" has 6 works of each of:
      | work  | title    | tags       | annotation                                  |
      | sea#  | Sails #  | sea,ships  | Ships sail the sea to distant harbours #    |
      | land# | Fields # | land,farms | Farmers plough the fields by the river #    |
      | road# | Roads #  | land,sea   | A road runs from the farms to the harbour # |
    And the user grades the works "sea1, sea2, sea3, sea4, sea5, sea6" of "predictsite" 5
    And the user grades the works "land1, land2, land3, land4, land5, land6" of "predictsite" 1
    When the user presses on the page of the models of "books":
      | press         |
      | fit the model |
    And the background has run
    Then every work of "predictsite" of "books" shows an expectation
    And the works "sea1, sea2, sea3, sea4, sea5, sea6" of "predictsite" of "books" are expected above the works "land1, land2, land3, land4, land5, land6"
    And the page of the background works lists:
      | work                   | of    | state | current       |
      | predictWorks           | books | done  | as of its run |
      | predictWorksByGrade    | books | done  |               |
      | predictWorksByInterest | books | done  |               |
    When the user grades the works "road1, road2, road3, road4, road5, road6" of "predictsite" 1
    And the user presses on the page of the models of "books":
      | press         |
      | fit the model |
    And the background has run
    Then every work of "predictsite" of "books" shows an expectation
    And the works "sea1, sea2, sea3, sea4, sea5, sea6" of "predictsite" of "books" are expected above the works "road1, road2, road3, road4, road5, road6"
