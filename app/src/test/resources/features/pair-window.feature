Feature: Two works compared as the screen of the duplicates shows a pair, and the pages of the pairs
  Any two works are compared as the screen of the duplicates shows a pair: each with the values its screen gives it,
  compared by what they share, its layers worked out as it is shown though no search kept it. The search keeps how rare
  every value is, and the pair as it keeps it is the pair worked out loose. A page of the pairs is chosen in the
  database: by a title wholly alike, by the authors, the open ones by the chance kept with them, the likeliest first, a
  pair answered struck out of them at once and back when the word is taken back. Of the sites "alpha" and "beta".

  @ci
  Scenario: Two works compared as a pair, kept by the search as worked out loose, chosen in the database
    Given the extension sends the works of "alpha":
      | work | title    | tags | annotation             |
      | p1   | The Mill | mill | A miller and his river |
    And the extension sends the works of "beta":
      | work | title                | tags | annotation                                |
      | p2   | The Mill             | mill | A miller and his river                    |
      | p3   | The Mill, translated | mill | A miller and his river, in another tongue |
    And the extension sends the works of "alpha":
      | work | title          | tags | annotation       |
      | p4   | The Mill Again | mill | The miller's son |
    # The tags of two sites are two till the user merges them: merged, the works of both share it
    When the user merges the tag of the site's "mill" of "beta" into that of its "mill" of "alpha"
    And the user opens the work "p1" of "alpha"
    And the user opens the work "p2" of "beta"
    Then the window of the pair of "p1" of "alpha" and "p2" of "beta" of "books" shows them in order, the second titled "The Mill", unanswered, each with the tags its screen gives it
    When the background has run
    Then the window of the pair of "p1" of "alpha" and "p2" of "beta" of "books" finds their titles alike
    And the index of the list of "books" holds the tags of the works "p1" of "alpha" and "p2" of "beta"
    When the user looks for the works' duplicates of "books"
    Then the search of the duplicates of "books" keeps how rare the tag "mill" of "alpha" is
    And the pair of "p1" of "alpha" and "p2" of "beta" of "books" the search kept is as worked out loose
    And the open pairs of "books" are the likeliest first, the works "p1" of "alpha" and "p2" of "beta" among them
    When the user says the work "p1" of "alpha" and the work "p2" of "beta" of "books" are different
    Then the works "p1" of "alpha" and "p2" of "beta" of "books" are struck out of the open pairs, one fewer, among those said different
    When the user takes back the word on the works "p1" of "alpha" and "p2" of "beta" of "books"
    Then the works "p1" of "alpha" and "p2" of "beta" of "books" are among the open pairs
    # Made one work by another way than its own answer - a work's screen -: struck out as the page is chosen
    When the user links the work "p1" of "alpha" to the work "p2" of "beta"
    Then the works "p1" of "alpha" and "p2" of "beta" of "books" are no open pair
    When the user unlinks the work "p1" of "alpha" from the work "p2" of "beta"
    Then the open pairs of "books" chosen by a title wholly alike are every one of those alike, fewer than all
    And the open pairs of "books" chosen by the authors are each of one author
