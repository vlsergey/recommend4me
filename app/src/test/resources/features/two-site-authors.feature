Feature: The authors of two sites merged on the evidence of their works, never of their names
  One name on two sites is no one author; two authors are offered to be one once their works are one and the authors'
  duplicates are looked for, the pairs of their works shown, the rest apart, each author with their page on the site,
  a work with its other authors; told apart or partly one, they are offered no more, till the word is taken back; one
  writer, merged, offered no more, a site's author taken out told apart. Of the sites "alpha" and "beta", the books.

  @ci
  Scenario: Authors are merged on the evidence of their works, never of their names
    Given the site "alpha" has the works:
      | work | title    | authors    |
      | ta1  | The Barn | ta-ann:Ann |
    And the site "beta" has the works:
      | work | title    | authors           |
      | ta2  | The Barn | ta-anna-b:Anna Bx |
    And the site "alpha" has the works:
      | work | title     | authors    |
      | ta3  | The Field | ta-ann:Ann |
    And the site "beta" has the works:
      | work | title    | authors    |
      | ta4  | The Pond | ta-ann:Ann |
    Then the author "ta-ann" of "alpha" shows:
      | accounts | ta-ann of alpha |
    And the offer of the authors "ta-ann of alpha" and "ta-anna-b of beta" shows:
      | offered | no |
    When the user says of the pairs of works of "books":
      | first        | second      | word |
      | ta1 of alpha | ta2 of beta | SAME |
    # Offered by a search alone, the user pressing for it as for the works'
    Then the offer of the authors "ta-ann of alpha" and "ta-anna-b of beta" shows:
      | offered | no |
    When the user looks for the duplicates of the authors of "books"
    Then the offer of the authors "ta-ann of alpha" and "ta-anna-b of beta" shows:
      | offered            | yes                                   |
      | matching           | 1                                     |
      | pairs of works     | ta1 of alpha and ta2 of beta          |
      | rest of the first  | ta3 of alpha                          |
      | page of the first  | none                                  |
      | page of the second | https://beta.example/author/ta-anna-b |
    # Found by the sites of the works of either, not by a site of neither's
    And the offers of two authors of "books" chosen "offered; of the author ta-ann of alpha; on the sites alpha, beta" show:
      | first           | second            | listed |
      | ta-ann of alpha | ta-anna-b of beta | yes    |
    And the offers of two authors of "books" chosen "offered; of the author ta-ann of alpha; off the sites beta" show:
      | first           | second            | listed |
      | ta-ann of alpha | ta-anna-b of beta | no     |
    And the offers of two authors of "books" chosen "offered; of the author ta-ann of alpha; on the sites gamma" show:
      | first           | second            | listed |
      | ta-ann of alpha | ta-anna-b of beta | no     |
    When the site "beta" has the works:
      | work | title    | authors                      |
      | ta2  | The Barn | ta-anna-b:Anna Bx,ta-bob:Bob |
    Then the offer of the authors "ta-ann of alpha" and "ta-anna-b of beta" shows:
      | others of the first's work  | none                                         |
      | others of the second's work | ta-bob at https://beta.example/author/ta-bob |
    When the site "beta" has the works:
      | work | title    | authors           |
      | ta2  | The Barn | ta-anna-b:Anna Bx |

    # Told apart, or partly one: offered no more, each word kept apart, till it is taken back
    When the user says of the pairs of authors:
      | first           | second            | word      |
      | ta-ann of alpha | ta-anna-b of beta | DIFFERENT |
    Then the offer of the authors "ta-ann of alpha" and "ta-anna-b of beta" shows:
      | offered | no |
    And the offers of two authors of "books" chosen "said different" show:
      | first           | second            | listed |
      | ta-ann of alpha | ta-anna-b of beta | yes    |
    And the offers of two authors of "books" chosen "said partly one" show:
      | first           | second            | listed |
      | ta-ann of alpha | ta-anna-b of beta | no     |
    When the user says of the pairs of authors:
      | first           | second            | word       |
      | ta-ann of alpha | ta-anna-b of beta | taken back |
      | ta-ann of alpha | ta-anna-b of beta | PARTIAL    |
    Then the offer of the authors "ta-ann of alpha" and "ta-anna-b of beta" shows:
      | offered | no |
    And the offers of two authors of "books" chosen "said partly one" show:
      | first           | second            | listed |
      | ta-ann of alpha | ta-anna-b of beta | yes    |
    And the offers of two authors of "books" chosen "said different" show:
      | first           | second            | listed |
      | ta-ann of alpha | ta-anna-b of beta | no     |
    And the offers of two authors of "books" chosen "of the author ta-anna-b of beta" show only:
      | first           | second            | said       |
      | ta-ann of alpha | ta-anna-b of beta | partly one |
    When the user says of the pairs of authors:
      | first           | second            | word       |
      | ta-ann of alpha | ta-anna-b of beta | taken back |

    # Every author with works listed, the most works first, by a name of theirs
    Then the authors of "books" chosen "all" show:
      | author            |
      | ta-ann of alpha   |
      | ta-anna-b of beta |
      | ta-ann of beta    |
    And the authors of "books" chosen "named like NA bx" show only:
      | author            |
      | ta-anna-b of beta |
    And the author "ta-ann" of "alpha" shows:
      | rest of the works | ta1 of alpha, ta3 of alpha |

    # One writer: merged, offered no more; a word of two who are one by now needs nothing or is refused
    When the user says of the pairs of authors:
      | first           | second            | word |
      | ta-ann of alpha | ta-anna-b of beta | SAME |
    Then the author "ta-anna-b" of "beta" shows:
      | accounts | ta-ann of alpha, ta-anna-b of beta |
    And the offers of two authors of "books" chosen "of the author ta-ann of alpha" show:
      | first           | second            | listed |
      | ta-ann of alpha | ta-anna-b of beta | no     |
    # A row read before the merge stays good: the author merged away answered on by their site's name
    When the user says of the pairs of authors:
      | first             | second         | word      |
      | ta-anna-b of beta | ta-ann of beta | DIFFERENT |
    # The two works of the two authors told apart show them so
    Then the pair of works "ta3 of alpha" and "ta4 of beta" of "books" shows side by side:
      | field   | compared by                              |
      | authors | author kin said different, letters alike |
    When the user says of the pairs of authors:
      | first             | second            | word       |
      | ta-anna-b of beta | ta-ann of beta    | taken back |
      | ta-ann of alpha   | ta-anna-b of beta | SAME       |
    Then saying of the pairs of authors is refused:
      | first           | second            | word      | refusal                 |
      | ta-ann of alpha | ta-anna-b of beta | DIFFERENT | authorsOne              |
      | ta-ann of alpha | nobody of beta    | DIFFERENT | noSuchAuthor, not found |
    And the authors of "books" chosen "merged" show:
      | author          | accounts                           |
      | ta-ann of alpha | ta-ann of alpha, ta-anna-b of beta |
    When the user takes the author "ta-anna-b" of "beta" out of its author
    Then the author "ta-anna-b" of "beta" shows:
      | accounts | ta-anna-b of beta |
    And the offer of the authors "ta-ann of alpha" and "ta-anna-b of beta" shows:
      | offered | no |
    And the user says of the pairs of authors:
      | first           | second            | word       |
      | ta-ann of alpha | ta-anna-b of beta | taken back |
    And the user says of the pairs of works of "books":
      | first        | second      | word       |
      | ta1 of alpha | ta2 of beta | taken back |
