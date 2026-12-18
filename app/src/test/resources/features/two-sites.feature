Feature: One work on two sites, and the works found by their words
  A work on two sites is one work: its cover its own item's, else another site's; a grade of either of both; its form
  one through either of its items, what every site says standing above the field. An item written at once by several
  writers is whole by one of them. Search follows the words the sites publish. A tag the user adds is available
  in the list filter. Of the sites "alpha" and "beta", the books.

  @ci
  Scenario: The cover of a work is its own item's, else another site's
    Given the host of the pictures gives "cover.png" of the colour "3060c0"
    And the extension sends the works of "alpha":
      | work | title     | tags | annotation                      | pictures  |
      | c1   | The Cover | sea  | A work with a cover on one site | cover.png |
    And the extension sends the works of "beta":
      | work | title     | tags | annotation                      |
      | c2   | The Cover | sea  | A work with a cover on one site |
    Then the work "c2" of "beta" shows:
      | cover | none |
    When the user links the work "c1" of "alpha" to the work "c2" of "beta"
    Then the work "c1" of "alpha" shows:
      | cover | c1 of alpha |
    And the work "c2" of "beta" shows:
      | cover | c1 of alpha |
    # The pictures of the site's page stay its own
    And the work "c2" of "beta" shows:
      | pictures | 0 |
    When the user unlinks the work "c1" of "alpha" from the work "c2" of "beta"

  @ci
  Scenario: One work on two sites is one work: a grade of either is of both, each its own after the link is taken back
    Given the extension sends the works of "alpha":
      | work | title          | tags | annotation                                   |
      | a1   | The Lighthouse | sea  | A keeper of a lighthouse waits for the storm |
    And the extension sends the works of "beta":
      | work | title          | tags  | annotation                                   |
      | b9   | The Lighthouse | ocean | A keeper of a lighthouse waits for the storm |
    When the user links the work "a1" of "alpha" to the work "b9" of "beta"
    And the user grades the work "a1" of "alpha" 4
    Then the work "b9" of "beta" shows:
      | grade | 4 |
    When the user unlinks the work "a1" of "alpha" from the work "b9" of "beta"
    And the user grades the work "b9" of "beta" 2
    Then the work "a1" of "alpha" shows:
      | grade | 4 |
    When the user takes back the grades of the works "a1" of "alpha"
    And the user takes back the grades of the works "b9" of "beta"

  @ci
  Scenario: The form of a work is one through either of its items, what every site says above the field
    Given the extension sends the works of "alpha":
      | work | title       | tags        | annotation        |
      | f1   | The Harbour | harbour-one | A harbour at dusk |
    And the extension sends the works of "beta":
      | work | title       | tags        | annotation        |
      | f2   | The Harbour | harbour-two | A harbour at dusk |
    When the user links the work "f1" of "alpha" to the work "f2" of "beta"
    Then above the tags of the work "f1" of "alpha" the sites say:
      | alpha | harbour-one |
      | beta  | harbour-two |
    And above the tags of the work "f2" of "beta" the sites say:
      | alpha | harbour-one |
      | beta  | harbour-two |
    # Each site's tags, of either item, in the order of their chances
    And the work "f1" of "alpha" shows among its tags:
      | harbour-one | site |
    And the work "f1" of "alpha" shows among its tags:
      | harbour-two | site |
    And the work "f2" of "beta" shows among its tags:
      | harbour-one | site |
    And the work "f2" of "beta" shows among its tags:
      | harbour-two | site |
    When the user unlinks the work "f1" of "alpha" from the work "f2" of "beta"

  @ci
  Scenario: One work written at once by several writers - its pages sent of several tabs - is whole by each
    Then a work of "alpha" written at once by 8 writers is whole by each, 30 times over

  @ci
  Scenario: A tag the user adds filters the list without changing the words of a work
    Given the interface is in English
    And the extension sends the works of "alpha":
      | work | title      | tags  | annotation          |
      | q3   | Deep water | water | Waves over the reef |
    When the background has run
    Then the works of "books" found by "water" include the work "q3" of "alpha"
    When the user answers on the works of "alpha":
      | work | field | value    | answer |
      | q3   | tags  | Mermaids | yes    |
    And the background has run
    Then the list of the works of "alpha", a value of a field shown alone, lists:
      | field | value          | work | listed |
      | tags  | named Mermaids | q3   | yes    |
    And the search of "books" by "mermaids" finds the work "q3" of "alpha": not by its words
    And the search of "books" by "water" finds the work "q3" of "alpha": by its words

  @ci
  Scenario: A text its site changed reaches the search: the work found by its new words, by its old no more
    Given the interface is in English
    And the extension sends the works of "alpha":
      | work | title  | tags  | annotation                             |
      | fp1  | Prints | print | A keeper of lighthouses counts the gulls |
    When the background has run
    Then the works of "books" found by "lighthouses gulls" include the work "fp1" of "alpha"
    # The site's page read again, of another annotation: the index of the list and the text's vector made anew
    When the extension sends the works of "alpha":
      | work | title  | tags  | annotation                               |
      | fp1  | Prints | print | A baker of pretzels sells the croissants |
    And the background has run
    Then the works of "books" found by "pretzels croissants" include the work "fp1" of "alpha"
    And the works of "books" found by "lighthouses gulls" do not include the work "fp1" of "alpha"

  @ci
  Scenario: A search finds the works by their words, the likest first
    # Words no other scenario's works say: a work of the other words found by meaning as near would stand in the way
    Given the extension sends the works of "alpha":
      | work | title       | tags   | annotation                                          |
      | q1   | Night watch | watch  | An orchard keeper counts the cider barrels at night |
      | q2   | Gardens     | garden | Roses and tulips in a spring garden                 |
    When the background has run
    Then the works of "books" found by "cider barrels" begin with the work "q1" of "alpha"
