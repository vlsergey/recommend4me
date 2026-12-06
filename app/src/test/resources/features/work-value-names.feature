Feature: A work keeps its values' names as the site's page wrote them
  A work keeps every value's key and its name as the site's page wrote it (user, 2026-11-18: "ideally a work keeps
  both — the tags and the names"): a name written anew replaces it, a value given with no name keeps the one it had.

  Scenario: A work's values keep the names the page wrote
    Given the site "alpha" has the works:
      | work | title | tags |
      | fn1  | Lorem | hay  |
    When the site's page of the work "fn1" of "alpha" gives its tags "t1=One, t2=Two"
    Then the site of the work "fn1" of "alpha" says:
      | tag | One, Two |
    # The site writes a tag's name anew; another page gives the keys alone
    When the site's page of the work "fn1" of "alpha" gives its tags "t1=Uno, t2=Two"
    And the site's page of the work "fn1" of "alpha" gives its tags "t1, t2"
    Then the site of the work "fn1" of "alpha" says:
      | tag | Uno, Two |
