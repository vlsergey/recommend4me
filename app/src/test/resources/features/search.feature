Feature: The search of the works by their words and their meaning
  The works found for a line are read against the line by the reranker, when the user has one: what it says of a
  work is a feature of the order, kept for the line — a search of it again reads it instead of asking the reranker.

  Scenario: The works found are read against the line by the reranker, what it said kept
    Given the site "penneda" has the work "sk1" titled "The dragon of the hill" by the author "sk-hero" named "Hero" in "en":
      """
      The dragon sleeps on the hill. The hero walks on.

      The hero walks on the hill, the dragon sleeps.
      """
    And the site "penneda" has the work "sk2" titled "The hill" by the author "sk-hero" named "Hero" in "en":
      """
      The hero walks on. The hill sleeps.
      """
    And the reranker's model is in the folder of the models
    When the user searches the works of "penned" for "hill"
    Then the reranker's word on the works of "penned" found for "hill" is kept
    When the user searches the works of "penned" for "hill"
    Then the reranker's word on the works of "penned" found for "hill" is kept
