Feature: The user's history
  Every grade and mark of interest as it stands, of every source, the newest first, a page at a time: a grade given by
  mistake, its work gone from the list it was given in, is found there and taken back. Of the content type of two sites
  ("penned").

  Scenario: The grades and the marks of interest stand in the history, the newest first, a page at a time
    Given the extension sends a page of the work "hi1" of "penneda"
    And the extension sends a page of the work "hi2" of "penneda"
    When the user grades the work "hi1" of "penneda" 4
    And the user marks the work "hi2" of "penneda" interesting
    Then the history begins with the mark of interest of "hi2" of "penneda" titled "A tale of hi2"
    And the history goes on with the grade 4 of "hi1" of "penneda" titled "A tale of hi1"
    And the history read an entry a page goes from "hi2" of "penneda" on to "hi1" of "penneda"

  Scenario: A mark of interest on a work of two items of one site stands by the first of them
    Given the extension sends a page of the work "hi3" of "penneda"
    And the extension sends a page of the work "hi4" of "penneda"
    And the user says the work "hi3" of "penneda" and the work "hi4" of "penneda" of "penned" are one work
    When the user marks the work "hi4" of "penneda" interesting
    Then the history begins with the mark of interest of "hi3" of "penneda" titled "A tale of hi3"
