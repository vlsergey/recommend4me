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
    Then the author "ap-bea" of "beta" is the author "ap-ann" of "alpha"
    And the author "ap-bea" of "beta" counts 0 works
    # A work of hers on beta: still one with Ann
    When the site "beta" has the works:
      | work | title | authors    |
      | ap2  | Ipsum | ap-bea:Bea |
    Then the author "ap-bea" of "beta" counts 1 work
    And the author "ap-bea" of "beta" is the author "ap-ann" of "alpha"
    And the author "ap-ann" of "alpha" is merged by nothing
    And the author "ap-bea" of "beta" is merged by the place the page of "Ann" of "alpha" lists
    # Taken out by the user: told apart, the page read again merges them no more
    When the user takes the author "ap-bea" of "beta" out of its author
    And the page of the author "ap-ann" of "alpha" lists the places "https://beta.example/author/ap-bea"
    Then the author "ap-bea" of "beta" is not the author "ap-ann" of "alpha"
    And the author "ap-bea" of "beta" is merged by nothing
    # The word taken back: the place her page lists makes them one again at once, marked by it
    When the user takes back the word on the authors "ap-ann" of "alpha" and "ap-bea" of "beta"
    Then the author "ap-bea" of "beta" is the author "ap-ann" of "alpha"
    And the author "ap-bea" of "beta" is merged by the place the page of "Ann" of "alpha" lists
    # Her page lists the place no more, the two taken apart and the word taken back: merged by the user, marked as theirs
    When the page of the author "ap-ann" of "alpha" lists the places ""
    And the user takes the author "ap-bea" of "beta" out of its author
    And the user takes back the word on the authors "ap-ann" of "alpha" and "ap-bea" of "beta"
    Then the author "ap-bea" of "beta" is not the author "ap-ann" of "alpha"
    When the user says the authors "ap-ann" of "alpha" and "ap-bea" of "beta" are one-person
    Then the author "ap-ann" of "alpha" is merged by nothing
    And the author "ap-bea" of "beta" is merged by the user

  Scenario: An author named twice, as the place of two, is bound once
    When the author "twice" of "beta" is bound twice at once
    Then the site "beta" keeps the author "twice"

  Scenario: A place given by the name is the account of the site's own key of that name
    Given the site "alpha" has the works:
      | work | title  | authors    |
      | ap5  | Fortis | ap-dan:Dan |
    And the site "beta" has the works:
      | work | title | authors       |
      | ap6  | Liber | ap-cat:Cat Ap |
    # Dan's page lists beta's page of the account by its name: the account of its own key, no other made
    When the page of the author "ap-dan" of "alpha" lists the places "https://beta.example/author/name:Cat Ap"
    Then the author "ap-cat" of "beta" is the author "ap-dan" of "alpha"
    And the site "beta" keeps no author "name:Cat Ap"

  Scenario: An account given by the name before its own key was known is folded into it by the search of the authors
    Given the site "alpha" has the works:
      | work | title  | authors    |
      | ap7  | Clarus | ap-eve:Eve |
    # Eve's page lists beta's page of an account by its name, of no key known yet: an account by the name
    When the page of the author "ap-eve" of "alpha" lists the places "https://beta.example/author/name:Fay Ap"
    Then the site "beta" keeps the author "name:Fay Ap"
    # The account's own key comes with a work of it; the search of the authors folds the one by the name into it
    When the site "beta" has the works:
      | work | title | authors       |
      | ap8  | Altus | ap-fay:Fay Ap |
    And the user looks for the authors' duplicates of "books"
    Then the site "beta" keeps no author "name:Fay Ap"
    And the site "beta" keeps the author "ap-fay"
