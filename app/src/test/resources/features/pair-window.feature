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
    # Asked either way round, the first the work of the first site
    Then the pair of works "p1 of alpha" and "p2 of beta" of "books" shows side by side:
      | field       | first                  | second                 | compared by                 |
      | work        | p1 of alpha            | p2 of beta             |                             |
      | title       | The Mill               | The Mill               | letters alike               |
      | description | A miller and his river | A miller and his river | letters alike, not measured |
      | tags        | mill                   | mill                   | values                      |
    And the pairs of works of "books" show:
      | first       | second     | word |
      | p1 of alpha | p2 of beta | none |
    When the background has run
    Then the pair of works "p1 of alpha" and "p2 of beta" of "books" shows side by side:
      | field       | first                  | second                 | compared by                  |
      | description | A miller and his river | A miller and his river | letters alike, meaning alike |
    When the user looks for the duplicates of the works of "books"
    Then the search of the duplicates of "books" kept the pair of works "p1 of alpha" and "p2 of beta" as its window works it out
    And the duplicates of "books" chosen "open" show:
      | first       | second     | listed |
      | p1 of alpha | p2 of beta | yes    |
    When the user says of the pairs of works of "books":
      | first       | second     | word      |
      | p1 of alpha | p2 of beta | DIFFERENT |
    Then the duplicates of "books" chosen "open" are 1 fewer than when last shown
    And the duplicates of "books" chosen "open" show:
      | first       | second     | listed |
      | p1 of alpha | p2 of beta | no     |
    And the duplicates of "books" chosen "said DIFFERENT" show:
      | first       | second     | listed |
      | p1 of alpha | p2 of beta | yes    |
    When the user says of the pairs of works of "books":
      | first       | second     | word       |
      | p1 of alpha | p2 of beta | taken back |
    Then the duplicates of "books" chosen "open" show:
      | first       | second     | listed |
      | p1 of alpha | p2 of beta | yes    |
    And the duplicates of "books" chosen "open, of a title alike" show:
      | first       | second     | listed |
      | p1 of alpha | p2 of beta | yes    |
      | p1 of alpha | p3 of beta | no     |
    And the duplicates of "books" chosen "open, of one author" show:
      | first       | second     | listed |
      | p1 of alpha | p2 of beta | no     |
    # Made one work by another way than its own answer - a work's screen -: struck out as the page is chosen
    When the user links the work "p1" of "alpha" to the work "p2" of "beta"
    Then the duplicates of "books" chosen "open" show:
      | first       | second     | listed |
      | p1 of alpha | p2 of beta | no     |
    And the user unlinks the work "p1" of "alpha" from the work "p2" of "beta"
