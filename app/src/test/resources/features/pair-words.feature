Feature: The user's word on a pair of works, as the application keeps it
  A word on two works is carried across the works it makes one - said of one of two works one, of the other; said before
  two were one, of the work that joins them; taken back of every pair of the two works' groups -; a word "different"
  of two works a site then puts in one series is taken back in the queue and refused while the series holds them, in
  the journal so; every word is in the journal, the newest undone giving the pair the word before, an older one not. Of
  the sites "site", "alpha" and "beta", the books.

  @ci
  Scenario: A word "different" of two works one series of a site then holds is taken back, and refused while it holds
    Given the extension sends the works of "site":
      | work | title    | tags  | annotation          | series |
      | sd1  | Saga One | river | The first of a saga | saga   |
    And the extension sends the works of "site":
      | work | title    | tags  | annotation           |
      | sd2  | Saga Two | river | The second of a saga |
    When the user says the work "sd1" of "site" and the work "sd2" of "site" of "books" are different
    Then the user's word on the works "sd1" of "site" and "sd2" of "site" of "books" is "DIFFERENT"
    # The site puts the second in the series too: the word not heeded at once, and taken back in the queue
    Given the extension sends the works of "site":
      | work | title    | tags  | annotation           | series |
      | sd2  | Saga Two | river | The second of a saga | saga   |
    Then the window of the pair of "sd1" of "site" and "sd2" of "site" of "books" shows the site's series
    When the background has run
    Then the user's word on the works "sd1" of "site" and "sd2" of "site" of "books" is none
    And the journal of "books" tells the word "DIFFERENT" on "sd1" of "site" and "sd2" of "site" taken back for the site's series
    And saying the works "sd1" of "site" and "sd2" of "site" of "books" different is refused: "seriesHolds"
    And the user's word on the works "sd1" of "site" and "sd2" of "site" of "books" is none

  @ci
  Scenario: A word "different" of two works joined in one series through a third work is taken back
    Given the extension sends the works of "site":
      | work | title         | tags  | annotation               | series    |
      | sj1  | Chronicle One | river | The first of a chronicle | chronicle |
    And the extension sends the works of "site":
      | work | title           | tags  | annotation                |
      | sj2  | Chronicle Two   | river | The second of a chronicle |
      | sj3  | Chronicle Three | river | The third of a chronicle  |
    When the user says the work "sj2" of "site" and the work "sj3" of "site" of "books" are of one series
    And the user says the work "sj1" of "site" and the work "sj2" of "site" of "books" are different
    Then the user's word on the works "sj1" of "site" and "sj2" of "site" of "books" is "DIFFERENT"
    # The site puts the third in the first's series: the three one series, the word on the first two taken back
    Given the extension sends the works of "site":
      | work | title           | tags  | annotation               | series    |
      | sj3  | Chronicle Three | river | The third of a chronicle | chronicle |
    When the background has run
    Then the user's word on the works "sj1" of "site" and "sj2" of "site" of "books" is none

  @ci
  Scenario: A word on a pair is carried across one work: said of one of two works one, of the other
    Given the extension sends the works of "alpha":
      | work | title    | tags  | annotation             |
      | m1   | The Mill | river | A miller and his river |
    And the extension sends the works of "beta":
      | work | title                | tags  | annotation                                |
      | m2   | The Mill             | river | A miller and his river                    |
      | m3   | The Mill, translated | river | A miller and his river, in another tongue |
    And the extension sends the works of "alpha":
      | work | title          | tags  | annotation       |
      | m4   | The Mill Again | river | The miller's son |
    When the user says the work "m1" of "alpha" and the work "m2" of "beta" of "books" are one work
    Then the word on the works "m1" of "alpha" and "m2" of "beta" of "books" is "SAME"
    When the user says the work "m1" of "alpha" is a translation of the work "m3" of "beta" of "books"
    Then the works "m2" of "beta" and "m3" of "beta" of "books" are related as "TRANSLATION"
    And the screen of the work "m2" of "beta" shows it of the items "m1 of alpha, m2 of beta", related to "m3 of beta"
    And the screen of the work "m4" of "alpha" shows it of the items "m4 of alpha", related to ""
    And the pairs of a work the site "alpha" has not are refused, alone or with the work "m1" of "alpha"
    # Taken back of one pair: of every pair of the two works' groups
    When the user takes back the word on the works "m2" of "beta" and "m3" of "beta" of "books"
    Then the works "m1" of "alpha" and "m3" of "beta" of "books" are related as nothing
    And the works "m2" of "beta" and "m3" of "beta" of "books" are related as nothing
    # A word said before the works were one: carried to the work that joins them
    When the user says the work "m4" of "alpha" and the work "m3" of "beta" of "books" are different
    And the user says the work "m4" of "alpha" and the work "m1" of "alpha" of "books" are different
    Then the works "m4" of "alpha" and "m2" of "beta" of "books" are told different
    When the user says the work "m3" of "beta" and the work "m2" of "beta" of "books" are one work
    Then the works "m4" of "alpha" and "m3" of "beta" of "books" are told different
    And the works "m1" of "alpha" and "m3" of "beta" of "books" are related as nothing

  @ci
  Scenario: Every word on a pair is in the journal, a word undone gives the pair the word before
    Given the extension sends the works of "alpha":
      | work | title    | tags  | annotation      |
      | j1   | The Well | water | A well of water |
    And the extension sends the works of "beta":
      | work | title    | tags  | annotation      |
      | j2   | The Well | water | A well of water |
    When the user says the work "j1" of "alpha" and the work "j2" of "beta" of "books" are one work
    And the user says the work "j1" of "alpha" and the work "j2" of "beta" of "books" are different
    Then the journal of "books" tells of the works "j1" of "alpha" and "j2" of "beta" the words "DIFFERENT after SAME, SAME after none", the newest alone to undo, titled "The Well"
    # Undone, the pair is one work again - a word of the journal itself; an older word is not undone
    When the user undoes the newest word on the works "j1" of "alpha" and "j2" of "beta" of "books"
    Then the user's word on the works "j1" of "alpha" and "j2" of "beta" of "books" is "SAME"
    And the newest word of "books" on the works "j1" of "alpha" and "j2" of "beta" is "SAME after DIFFERENT"
    And undoing the word that was the oldest then, of "books", is refused
    # Taken back and undone: the word before stands again
    When the user takes back the word on the works "j1" of "alpha" and "j2" of "beta" of "books"
    Then the user's word on the works "j1" of "alpha" and "j2" of "beta" of "books" is none
    When the user undoes the newest word on the works "j1" of "alpha" and "j2" of "beta" of "books"
    Then the user's word on the works "j1" of "alpha" and "j2" of "beta" of "books" is "SAME"
