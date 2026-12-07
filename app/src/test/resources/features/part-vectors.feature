Feature: The vectors of the chapters of the works, a portion of works a turn
  Every part of the works of a turn is encoded, its windows — the works of several parts, of parts more than a batch of
  the encoder —, each part once; the portion's parts read by their works, not looked for past the last part given over
  the table (owner, 2026-11-24: a turn of 50 works of ficbook took 47 s, its every batch walking the parts of 1.4
  million works to the end of the table). A chapter of a date the stage's mark is past waits till the stage is to be
  done of every work again. Of a content type ("parted") and a site ("partsite") of their own: the stage the scenario
  sets at nought and turns by hand is of its works alone.

  Scenario: Every part of the works of the turns encoded, a part once
    # Of a work more parts than a batch of the encoder takes
    Given the site "partsite" has the works of chapters:
      | work | chapters |
      | pv1  | 2        |
      | pv2  | 7        |
      | pv3  | 12       |
    When the stage of the chapters' windows of "parted" turns, two works a portion, till none is left
    Then the chapters' windows of the works of "partsite" are:
      | work | with windows | waiting |
      | pv1  | 2            | 0       |
      | pv2  | 7            | 0       |
      | pv3  | 12           | 0       |

  Scenario: Chapters older than the stage's mark wait till it is at nought
    Given the site "partsite" has the works of chapters:
      | work | chapters |
      | pv4  | 1        |
    When the stage of the chapters' windows of "parted" turns, two works a portion, till none is left
    Then the chapters' windows of the works of "partsite" are:
      | work | with windows | waiting |
      | pv4  | 1            | 0       |
    When the site "partsite" has the works of chapters:
      | work | chapters | dated                 |
      | pv4  | 2        | past the stage's mark |
    And the stage of the chapters' windows of "parted" turns, two works a portion, till none is left
    Then the chapters' windows of the works of "partsite" are:
      | work | waiting |
      | pv4  | 1       |
    # The stage to be done of every work again: the chapter found
    When the stage of the chapters' windows of "parted" turns from the first work again, two works a portion, till none is left
    Then the chapters' windows of the works of "partsite" are:
      | work | with windows | waiting |
      | pv4  | 2            | 0       |
