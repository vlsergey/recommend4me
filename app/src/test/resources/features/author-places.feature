Feature: An author's places on other sites make one author of them
  An author's page listing their page on another site as a place of theirs makes the two one author, marked as merged
  by it — at once, a work of the other known or not — and never two the user told apart; a merge of the user's is
  marked as theirs. The word that told them apart taken back, the place merges them again at once. A place given by
  the account's name is the account of the site's own key of that name; one of no key known yet an account by the
  name, folded into the key by the search of the authors once it comes.

  Scenario: A place an author's page lists merges the author there, marked by it, never one taken out
    Given the site "alpha" has the works:
      | work | title | authors    |
      | ap1  | Lorem | ap-ann:Ann |
    # Her page lists her page on beta, of no work known yet, and an address of no site
    When the page of the author "ap-ann" of "alpha" lists the places "https://beta.example/author/ap-bea, https://elsewhere.example/ap-ann"
    # One with Ann at once, of no work known on beta
    Then the author "ap-bea" of "beta" shows:
      | accounts                | ap-ann of alpha, ap-bea of beta |
      | works of ap-bea of beta | 0                               |
    # A work of hers on beta: still one with Ann
    When the site "beta" has the works:
      | work | title | authors    |
      | ap2  | Ipsum | ap-bea:Bea |
    Then the author "ap-bea" of "beta" shows:
      | accounts                  | ap-ann of alpha, ap-bea of beta          |
      | works of ap-bea of beta   | 1                                        |
      | ap-ann of alpha merged by | nothing                                  |
      | ap-bea of beta merged by  | the place the page of Ann of alpha lists |
    # Taken out by the user: told apart, the page read again merges them no more
    When the user takes the author "ap-bea" of "beta" out of its author
    And the page of the author "ap-ann" of "alpha" lists the places "https://beta.example/author/ap-bea"
    Then the author "ap-bea" of "beta" shows:
      | accounts                 | ap-bea of beta |
      | ap-bea of beta merged by | nothing        |
    # The word taken back: the place her page lists makes them one again at once, marked by it
    When the user says of the pairs of authors:
      | first           | second         | word       |
      | ap-ann of alpha | ap-bea of beta | taken back |
    Then the author "ap-bea" of "beta" shows:
      | accounts                 | ap-ann of alpha, ap-bea of beta          |
      | ap-bea of beta merged by | the place the page of Ann of alpha lists |
    # Her page lists the place no more, the two taken apart and the word taken back: merged by the user, marked as theirs
    When the page of the author "ap-ann" of "alpha" lists the places ""
    And the user takes the author "ap-bea" of "beta" out of its author
    And the user says of the pairs of authors:
      | first           | second         | word       |
      | ap-ann of alpha | ap-bea of beta | taken back |
    Then the author "ap-bea" of "beta" shows:
      | accounts | ap-bea of beta |
    When the user says of the pairs of authors:
      | first           | second         | word |
      | ap-ann of alpha | ap-bea of beta | SAME |
    Then the author "ap-ann" of "alpha" shows:
      | ap-ann of alpha merged by | nothing  |
      | ap-bea of beta merged by  | the user |

  Scenario: An author a page lists twice, by two addresses of one account, is bound once
    When the page of the author "tw-ann" of "alpha" lists the places "https://beta.example/author/twice, https://beta.example/author/twice?again"
    Then the author "twice" of "beta" shows:
      | known    | yes                            |
      | accounts | tw-ann of alpha, twice of beta |

  Scenario: A place given by the name is the account of the site's own key of that name
    Given the site "alpha" has the works:
      | work | title  | authors    |
      | ap5  | Fortis | ap-dan:Dan |
    And the site "beta" has the works:
      | work | title | authors       |
      | ap6  | Liber | ap-cat:Cat Ap |
    # Dan's page lists beta's page of the account by its name: the account of its own key, no other made
    When the page of the author "ap-dan" of "alpha" lists the places "https://beta.example/author/name:Cat Ap"
    Then the author "ap-cat" of "beta" shows:
      | accounts | ap-dan of alpha, ap-cat of beta |
    And the author "name:Cat Ap" of "beta" shows:
      | known | no |

  Scenario: An account given by the name before its own key was known is folded into it by the search of the authors
    Given the site "alpha" has the works:
      | work | title  | authors    |
      | ap7  | Clarus | ap-eve:Eve |
    # Eve's page lists beta's page of an account by its name, of no key known yet: an account by the name
    When the page of the author "ap-eve" of "alpha" lists the places "https://beta.example/author/name:Fay Ap"
    Then the author "name:Fay Ap" of "beta" shows:
      | known | yes |
    # The account's own key comes with a work of it; the search of the authors folds the one by the name into it
    When the site "beta" has the works:
      | work | title | authors       |
      | ap8  | Altus | ap-fay:Fay Ap |
    And the user looks for the duplicates of the authors of "books"
    Then the author "name:Fay Ap" of "beta" shows:
      | known | no |
    And the author "ap-fay" of "beta" shows:
      | known | yes |
