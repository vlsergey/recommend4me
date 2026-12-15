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
    # The works found shown before the reranker reads them against the line
    And the reranker's model is in the folder of the models
    When the user searches the works of "books" for "lamplighter wicks", the page coming in versions
    Then the page of the list of "books" came:
      | versions              | several                 |
      | first version holds   | v1 of alpha             |
      | cards                 | as the index holds them |
      | last version found in | v1 of alpha             |

  Scenario: A page's cards come as the index holds them, what their sites say and their facets read apart
    Given the site "alpha" has the works:
      | work | title   | tags   | authors                     |
      | g1   | Glances | glance | glancer:Glancer of Harbours |
    # A number the site states of a work and does not declare
    And the site "site" has the works:
      | work         | title          | numbers      |
      | undeclared-1 | Undeclared one | undeclared=1 |
    When the user lists the works of "books" of the site "alpha", 5 to a page
    Then the page of the list of "books" came:
      | versions                                        | one                                |
      | a number "undeclared" the site does not declare | on no card of undeclared-1 of site |
      | cards                                           | as the index holds them            |
      | cards read of their sites                       | whole but their facets             |
      | the facets of g1 of alpha read apart            | hold "Glancer of Harbours"         |
