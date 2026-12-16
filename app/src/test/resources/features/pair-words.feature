Feature: The user's word on a pair of works, as the application keeps it
  A word on two works is carried across the works it makes one - said of one of two works one, of the other; said before
  two were one, of the work that joins them; taken back of every pair of the two works' groups -; a word "different"
  of two works a site then puts in one series is taken back in the queue, in the journal so, and the word is refused on
  two works of one series - of a site, of the user's words "one series" or a chain of them; every word is in the journal, the newest undone giving the pair the word before, an older one not. Of
  the sites "site", "alpha" and "beta", the books.

  @ci
  Scenario: A word "different" of two works one series of a site then holds is taken back, and refused while it holds
    Given the extension sends the works of "site":
      | work | title    | tags  | annotation          | series |
      | sd1  | Saga One | river | The first of a saga | saga   |
    And the extension sends the works of "site":
      | work | title    | tags  | annotation           |
      | sd2  | Saga Two | river | The second of a saga |
    When the user says of the pairs of works of "books":
      | first       | second      | word      |
      | sd1 of site | sd2 of site | DIFFERENT |
    Then the pairs of works of "books" show:
      | first       | second      | word      |
      | sd1 of site | sd2 of site | DIFFERENT |
    # The site puts the second in the series too: the pair shown of the series at once, the word taken back in the queue
    Given the extension sends the works of "site":
      | work | title    | tags  | annotation           | series |
      | sd2  | Saga Two | river | The second of a saga | saga   |
    Then the pairs of works of "books" show:
      | first       | second      | word                 |
      | sd1 of site | sd2 of site | SERIES by the series |
    When the background has run
    Then the journal of "books" shows of the works "sd1 of site" and "sd2 of site":
      | word | before    | said by           |
      | none | DIFFERENT | the site's series |
    And saying of the pairs of works of "books" is refused:
      | first       | second      | word      | refusal     |
      | sd1 of site | sd2 of site | DIFFERENT | seriesHolds |
    And the journal of "books" shows of the works "sd1 of site" and "sd2 of site":
      | word | before    | said by           |
      | none | DIFFERENT | the site's series |

  @ci
  Scenario: A word "different" of two works joined in one series through a third work is taken back
    Given the extension sends the works of "site":
      | work | title         | tags  | annotation               | series    |
      | sj1  | Chronicle One | river | The first of a chronicle | chronicle |
    And the extension sends the works of "site":
      | work | title           | tags  | annotation                |
      | sj2  | Chronicle Two   | river | The second of a chronicle |
      | sj3  | Chronicle Three | river | The third of a chronicle  |
    When the user says of the pairs of works of "books":
      | first       | second      | word      |
      | sj2 of site | sj3 of site | SERIES    |
      | sj1 of site | sj2 of site | DIFFERENT |
    Then the pairs of works of "books" show:
      | first       | second      | word      |
      | sj1 of site | sj2 of site | DIFFERENT |
    # The site puts the third in the first's series: the three one series, the word on the first two taken back
    Given the extension sends the works of "site":
      | work | title           | tags  | annotation               | series    |
      | sj3  | Chronicle Three | river | The third of a chronicle | chronicle |
    When the background has run
    Then the journal of "books" shows of the works "sj1 of site" and "sj2 of site":
      | word | before    | said by           |
      | none | DIFFERENT | the site's series |
    And saying of the pairs of works of "books" is refused:
      | first       | second      | word      | refusal     |
      | sj1 of site | sj2 of site | DIFFERENT | seriesHolds |
      | sj1 of site | sj3 of site | DIFFERENT | seriesHolds |

  @ci
  Scenario: A word "different" of two works the user's words "one series" join is refused
    Given the extension sends the works of "site":
      | work | title       | tags  | annotation           |
      | su1  | Tales One   | river | The first of the tales  |
      | su2  | Tales Two   | river | The second of the tales |
      | su3  | Tales Three | river | The third of the tales  |
    When the user says of the pairs of works of "books":
      | first       | second      | word   |
      | su1 of site | su2 of site | SERIES |
      | su2 of site | su3 of site | SERIES |
    # Of one series by a chain of the words, and by a word of its own: "different" refused, "one series" taken back first
    Then saying of the pairs of works of "books" is refused:
      | first       | second      | word      | refusal     |
      | su1 of site | su3 of site | DIFFERENT | seriesHolds |
      | su1 of site | su2 of site | DIFFERENT | seriesHolds |
    When the user says of the pairs of works of "books":
      | first       | second      | word       |
      | su1 of site | su2 of site | taken back |
      | su1 of site | su2 of site | DIFFERENT  |
    Then the pairs of works of "books" show:
      | first       | second      | word      |
      | su1 of site | su2 of site | DIFFERENT |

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
    When the user says of the pairs of works of "books":
      | first       | second     | word        |
      | m1 of alpha | m2 of beta | SAME        |
      | m1 of alpha | m3 of beta | TRANSLATION |
    Then the pairs of works of "books" show:
      | first       | second     | word        |
      | m1 of alpha | m2 of beta | SAME        |
      | m2 of beta  | m3 of beta | TRANSLATION |
    And the screen of the work "m2" of "beta" shows it of the items "m1 of alpha, m2 of beta", related to "m3 of beta"
    And the screen of the work "m4" of "alpha" shows it of the items "m4 of alpha", related to ""
    And the pairs of a work the site "alpha" has not are refused, alone or with the work "m1" of "alpha"
    # Taken back of one pair: of every pair of the two works' groups
    When the user says of the pairs of works of "books":
      | first      | second     | word       |
      | m2 of beta | m3 of beta | taken back |
    Then the pairs of works of "books" show:
      | first       | second     | word |
      | m1 of alpha | m3 of beta | none |
      | m2 of beta  | m3 of beta | none |
    # A word said before the works were one: carried to the work that joins them
    When the user says of the pairs of works of "books":
      | first       | second      | word      |
      | m4 of alpha | m3 of beta  | DIFFERENT |
      | m4 of alpha | m1 of alpha | DIFFERENT |
    Then the pairs of works of "books" show:
      | first       | second     | word      |
      | m4 of alpha | m2 of beta | DIFFERENT |
    When the user says of the pairs of works of "books":
      | first      | second     | word |
      | m3 of beta | m2 of beta | SAME |
    Then the pairs of works of "books" show:
      | first       | second     | word      |
      | m4 of alpha | m3 of beta | DIFFERENT |
      | m1 of alpha | m3 of beta | SAME      |
    And the screen of the work "m1" of "alpha" shows it of the items "m1 of alpha, m2 of beta, m3 of beta", related to ""

  @ci
  Scenario: Every word on a pair is in the journal, a word undone gives the pair the word before
    Given the extension sends the works of "alpha":
      | work | title    | tags  | annotation      |
      | j1   | The Well | water | A well of water |
    And the extension sends the works of "beta":
      | work | title    | tags  | annotation      |
      | j2   | The Well | water | A well of water |
    When the user says of the pairs of works of "books":
      | first       | second     | word      |
      | j1 of alpha | j2 of beta | SAME      |
      | j1 of alpha | j2 of beta | DIFFERENT |
    Then the journal of "books" shows of the works "j1 of alpha" and "j2 of beta":
      | word      | before | to undo | titles                |
      | DIFFERENT | SAME   | yes     | The Well and The Well |
      | SAME      | none   | no      | The Well and The Well |
    # Undone, the pair is one work again - a word of the journal itself; an older word is not undone
    When the user undoes the newest word of the journal of "books" on the works "j1 of alpha" and "j2 of beta"
    Then the pairs of works of "books" show:
      | first       | second     | word |
      | j1 of alpha | j2 of beta | SAME |
    And the journal of "books" shows of the works "j1 of alpha" and "j2 of beta":
      | word | before    | to undo |
      | SAME | DIFFERENT | yes     |
    And undoing the oldest word of the journal of "books" on the works "j1 of alpha" and "j2 of beta" is refused
    # Taken back and undone: the word before stands again
    When the user says of the pairs of works of "books":
      | first       | second     | word       |
      | j1 of alpha | j2 of beta | taken back |
    Then the pairs of works of "books" show:
      | first       | second     | word |
      | j1 of alpha | j2 of beta | none |
    When the user undoes the newest word of the journal of "books" on the works "j1 of alpha" and "j2 of beta"
    Then the pairs of works of "books" show:
      | first       | second     | word |
      | j1 of alpha | j2 of beta | SAME |
