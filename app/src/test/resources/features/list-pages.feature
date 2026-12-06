Feature: A page of the list, in versions as a search makes them, its cards read in parts
  A page of the list of a search comes in versions as the search makes them, told apart by their works and their order
  alone, every one but the last telling what the search still does; its cards come as the index of the list holds
  them, what their sites' databases say and their facets read apart.

  Scenario: A search's page comes in versions, every one but the last telling what the search still does
    # Words no other scenario's works say, in the text the search reads: of every work of the books the first version
    # holds those it finds by them, however many the other scenarios made
    Given the site "alpha" has the works:
      | work | annotation                                   |
      | v1   | A lamplighter mends the wicks of the harbour |
      | v2   | Boats wait in the harbour for the tide       |
    When the user searches the works of "books" for "lamplighter wicks", the page coming in versions
    Then every version but the last tells the step of the search still at work, the last none
    And the first version holds the work "v1" of "alpha"
    And every version's cards are as the index of the list holds them
    And the last version shows what the search found in the work "v1" of "alpha"

  Scenario: A page's cards come as the index holds them, what their sites say and their facets read apart
    Given the site "alpha" has the works:
      | work | title   | tags   |
      | g1   | Glances | glance |
    And the index of the list of "books" written of what changed
    When the user lists the works of "books" of the site "alpha", 5 to a page
    Then the page comes whole at once
    And a number "undeclared" the site gives the work "g1" of "alpha" undeclared is on no card of it
    And the cards of the page of "books" are as the index of the list holds them
    And the cards of the page of "books" read of their sites are whole, their facets read apart
