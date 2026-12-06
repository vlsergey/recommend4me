Feature: The vectors of the chapters of the works, a portion of works a turn
  Every part of the works of a turn is encoded, its windows — the works of several parts, of parts more than a batch of
  the encoder —, each part once; the portion's parts read by their works, not looked for past the last part given over
  the table (owner, 2026-11-24: a turn of 50 works of ficbook took 47 s, its every batch walking the parts of 1.4
  million works to the end of the table). A chapter of a date the stage's mark is past waits till the stage is to be
  done of every work again. Of a content type ("parted") and a site ("partsite") of their own: the stage the scenario
  sets at nought and turns by hand is of its works alone.

  Scenario: Every part of the works of the turns encoded, a part once
    # Of a work more parts than a batch of the encoder takes
    Given the site "partsite" has the work "pv1" of 2 chapters
    And the site "partsite" has the work "pv2" of 7 chapters
    And the site "partsite" has the work "pv3" of 12 chapters
    When the stage of the chapters' windows of "parted" turns, two works a portion, till none is left
    Then every chapter of the work "pv1" of "partsite" has its windows, each once: 2 chapters
    And every chapter of the work "pv2" of "partsite" has its windows, each once: 7 chapters
    And every chapter of the work "pv3" of "partsite" has its windows, each once: 12 chapters

  Scenario: Chapters older than the stage's mark wait till it is at nought
    Given the site "partsite" has the work "pv4" of 1 chapter
    When the stage of the chapters' windows of "parted" turns, two works a portion, till none is left
    Then every chapter of the work "pv4" of "partsite" has its windows, each once: 1 chapters
    When the work "pv4" of "partsite" is given 2 chapters, the stage's mark past their date
    And the stage of the chapters' windows of "parted" turns, two works a portion, till none is left
    Then 1 chapter of the work "pv4" of "partsite" waits for its windows
    # The stage to be done of every work again: the chapter found
    When the stage of the chapters' windows of "parted" is to be done of every work again
    And the stage of the chapters' windows of "parted" turns, two works a portion, till none is left
    Then 0 chapters of the work "pv4" of "partsite" wait for its windows
