Feature: The search of the works by their words and their meaning
  The works found for a line are read against the line by the reranker, when the user has one: what it says of a
  work is a feature of the order, kept for the line — a search of it again reads it instead of asking the reranker.

  Scenario: The works found are read against the line by the reranker, what it said kept
    Given the site "penneda" has the works:
      | work | title                  | authors      |
      | sk1  | The dragon of the hill | sk-hero:Hero |
    And the user answers on the works of "penneda":
      | work | field     | value | answer |
      | sk1  | languages | en    | yes    |
    And the work "sk1" of "penneda" has the chapters:
      """
      The dragon sleeps on the hill. The hero walks on.

      The hero walks on the hill, the dragon sleeps.
      """
    And the site "penneda" has the works:
      | work | title    | authors      |
      | sk2  | The hill | sk-hero:Hero |
    And the user answers on the works of "penneda":
      | work | field     | value | answer |
      | sk2  | languages | en    | yes    |
    And the work "sk2" of "penneda" has the chapters:
      """
      The hero walks on. The hill sleeps.
      """
    And the reranker's model is in the folder of the models
    When the user searches the works of "penned" for "hill"
    Then the reranker's word on the works of "penned" found for "hill" is kept
    When the user searches the works of "penned" for "hill"
    Then the reranker's word on the works of "penned" found for "hill" is kept

  Scenario: A work found by the words of a chapter not read with it is shown with that chapter, its words marked
    Of the chapters of a work, those of the passage nearest to the line by meaning are read with its document; the
    words of the line said together in another are found there, read as the index asks for them.
    Given the site "penneda" has the works:
      | work | title | authors        |
      | sl1  | Night | sl-ann:Ann Sol |
    And the user answers on the works of "penneda":
      | work | field     | value | answer |
      | sl1  | languages | en    | yes    |
    And the work "sl1" of "penneda" has the chapters:
      """
      Lantern.

      The lantern by the harbour glowed all night long.
      """
    When the user searches the works of "penned" for "lantern harbour"
    Then the work "sl1" of "penneda" is shown found by the words "lantern by the harbour" of its "part:p1"

  Scenario: The order of the works found is learnt of the user's word on the snippets they were shown with
    Both works hold every word of the line, found by them whatever the closeness by meaning learnt of the words on
    them: of a work found by its meaning alone, a snippet judged not to answer is pushed below the floor of the meaning
    as the search learns of it, and is found no more when the line is searched again.
    Given the site "penneda" has the works:
      | work | title     | authors        |
      | sj1  | The ferry | sj-ann:Ann Lin |
    And the user answers on the works of "penneda":
      | work | field     | value | answer |
      | sj1  | languages | en    | yes    |
    And the work "sj1" of "penneda" has the chapters:
      """
      The ferry crosses the bay at dawn.
      """
    And the site "penneda" has the works:
      | work | title | authors      |
      | sj2  | Gulls | sj-bo:Bo Lin |
    And the user answers on the works of "penneda":
      | work | field     | value | answer |
      | sj2  | languages | en    | yes    |
    And the work "sj2" of "penneda" has the chapters:
      """
      Gulls circle over the bay, and the ferry waits.
      """
    When the user searches the works of "penned" for "ferry bay"
    And the user judges the work "sj1" of "penneda" as shown for "ferry bay" of "penned": FITS
    And the user judges the work "sj2" of "penneda" as shown for "ferry bay" of "penned": NOT
    And the user has the search of "penned" learn anew
    And the background has run
    Then the search of "penned" weighs the features the works are found by

  Scenario: What a reranker of another model said of the works found is forgotten as the application starts
    Given the extension sends the works of "penneda":
      | work |
      | sr1  |
    And a reranker of another model said its word on the work "sr1" of "penneda" found for "tide"
    And the reranker's model is in the folder of the models
    When the application starts again
    Then the word of the reranker of another model on the works of "penned" found for "tide" is kept no more

  Scenario: Of more windows near the line than it reads, the reranker reads a work of none of them by its passage nearest
    The reranker reads the 1 000 windows nearest to the line, a portion at a time, the order so far shown after every
    portion but the last; a work found whose windows are all farther is read by its document, its passage nearest to
    the line among it. Of a content type of its own ("chaptered").
    Given the site "chapteredsite" has the work "cw1" titled "Logbook" of 1050 chapters, each:
      """
      lantern harbour
      """
    And the site "chapteredsite" has the work "cw2" titled "Harbour" of 1 chapters, each:
      """
      The lantern of the old harbour, and the boats.
      """
    And the reranker's model is in the folder of the models
    When the user searches the works of "chaptered" for "lantern harbour"
    Then the reranker's word on the work "cw1" of "chapteredsite" found for "lantern harbour" is kept
    And the reranker's word on the work "cw2" of "chapteredsite" found for "lantern harbour" is kept
