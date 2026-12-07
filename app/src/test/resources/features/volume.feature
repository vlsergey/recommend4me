Feature: A site of more works than a portion
  The index of the list is written ten thousand changed works of a site at a time, every portion from where the one
  before left; and the search of the duplicates reads the texts of every work of a site of more than so many in one
  pass of the index, not by their keys. Of a content type of its own and its site ("massed"): no other scenario's list
  or search holds its works.

  @ci
  Scenario: Ten thousand works and more are listed every one, and two of one title are offered as one work
    Given the site "masseda" has 10001 works, each titled by words of its own
    And the site "masseda" has the work "m-copy" titled as its work "m7777"
    When the background has run
    Then the list of "massed" holds 10002 works
    When the user looks for the duplicates of the works of "massed"
    Then the work "m7777" of "masseda" is paired with the work "m-copy" of "masseda"
