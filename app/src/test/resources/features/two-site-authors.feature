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
    Then the author "ta-ann" of "alpha" is not the author "ta-ann" of "beta"
    And the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" are not offered
    When the user says the work "ta1" of "alpha" and the work "ta2" of "beta" of "books" are one work
    # Offered by a search alone, the user pressing for it as for the works'
    Then the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" are not offered
    When the user looks for the authors' duplicates of "books"
    Then the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" are offered by the works "ta1" and "ta2", the rest of the first "ta3"
    And the offer of the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" is found by the sites "alpha, beta" of either, not by "beta" of neither nor by "gamma" of either
    And in the offer of the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" the second has the page "https://beta.example/author/ta-anna-b", the first none
    When the site's page of the work "ta2" of "beta" gives its authors "ta-anna-b=Anna Bx, ta-bob=Bob"
    And the background has run
    Then in the offer of the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" the second's work is by "ta-bob" too, of the page "https://beta.example/author/ta-bob", the first's by no other
    When the site's page of the work "ta2" of "beta" gives its authors "ta-anna-b=Anna Bx"
    And the background has run

    # Told apart, or partly one: offered no more, each word kept apart, till it is taken back
    When the user says the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" are different
    Then the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" are not offered
    And the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" are among those said "different"
    When the user takes back the word on the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta"
    And the user says the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" are partly-one
    Then the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" are not offered
    And the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" are among those said "partly one"
    And every pair of the author "ta-anna-b" of "beta" is said partly one
    When the user takes back the word on the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta"

    # Every author with works listed, the most works first, by a name of theirs
    Then the authors of "books" list "ta-ann" of "alpha" before "ta-anna-b of beta, ta-ann of beta"
    And the authors of "books" named like "NA bx" are "ta-anna-b" of "beta" alone
    And the author "ta-ann" of "alpha" has the rest of its works "ta1, ta3"

    # One writer: merged, offered no more; a word of two who are one by now needs nothing or is refused
    When the user says the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" are one-person
    Then the author "ta-anna-b" of "beta" is the author "ta-ann" of "alpha"
    And no offer pairs the author "ta-ann" of "alpha" with itself
    # A row read before the merge stays good: the author merged away answered on by their site's name
    When the user says the authors "ta-anna-b" of "beta" and "ta-ann" of "beta" are different
    Then the authors "ta-ann" of "alpha" and "ta-ann" of "beta" are told apart
    When the user takes back the word on the authors "ta-anna-b" of "beta" and "ta-ann" of "beta"
    And the user says the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" are one-person
    Then saying the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" are different is refused: they are one
    And saying the authors "ta-ann" of "alpha" and "nobody" of "beta" are different is refused: no such author
    And the merged authors of "books" list "ta-ann" of "alpha" of the site's authors "ta-ann, ta-anna-b"
    When the user takes the author "ta-anna-b" of "beta" out of its author
    Then the author "ta-anna-b" of "beta" is not the author "ta-ann" of "alpha"
    And the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta" are not offered
    And the user takes back the word on the authors "ta-ann" of "alpha" and "ta-anna-b" of "beta"
    And the user takes back the word on the works "ta1" of "alpha" and "ta2" of "beta" of "books"
