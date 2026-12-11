@ci
Feature: The card of a work opened, prepared with no write
  The card of a work opened is prepared with no write (owner, 2026-11-30: "without a write to the database at all -
  let the standard work of scoring write it"): its prediction made on the spot by the models kept and shown, nothing
  planned in the queue by the opening.

  Scenario: A work opened shows its prediction made on the spot, and plans nothing
    Given the site "alpha" has the works:
      | work | title    | tags |
      | wo1  | Opened 1 | land |
    And the user grades the work "wo1" of "alpha" 1
    And the site "alpha" has the works:
      | work | title    | tags |
      | wo2  | Opened 2 | sea  |
    And the user grades the work "wo2" of "alpha" 5
    And the site "alpha" has the works:
      | work | title    | tags |
      | wo3  | Opened 3 | land |
    And the user grades the work "wo3" of "alpha" 1
    And the site "alpha" has the works:
      | work | title    | tags |
      | wo4  | Opened 4 | sea  |
    And the user grades the work "wo4" of "alpha" 5
    And the site "alpha" has the works:
      | work | title    | tags |
      | wo5  | Opened 5 | land |
    And the user grades the work "wo5" of "alpha" 1
    And the site "alpha" has the works:
      | work | title    | tags |
      | wo6  | Opened 6 | sea  |
    And the user grades the work "wo6" of "alpha" 5
    And the site "alpha" has the works:
      | work | title    | tags |
      | wo7  | Opened 7 | land |
    And the user grades the work "wo7" of "alpha" 1
    And the site "alpha" has the works:
      | work | title    | tags |
      | wo8  | Opened 8 | sea  |
    And the user grades the work "wo8" of "alpha" 5
    And the site "alpha" has the works:
      | work | title    | tags |
      | wox  | Unopened | sea  |
    And the user has the model of the grades of "books" fitted
    When the user opens the work "wox" of "alpha"
    Then its card shows the prediction made on the spot, the opening planning nothing
    And the user takes back the grades of the works "wo1, wo2, wo3, wo4, wo5, wo6, wo7, wo8" of "alpha"
