Feature: The site's pages and the works' tags as the application's interface
  The extension's view of a work's page and of a list, the tags worked out of the site's confirmed and taken away, a
  tag added by its name, the expectation of a work explained, the scorers compared, the series of a work, the works
  found for a link, a work captured just now judged as its page is opened. Of a site of its own ("tagsite"), its
  fields learnt by the bilinear suggester, over the catalogue of space and dragons.

  Background:
    Given the fields of the site "tagsite" are learnt by "bilinear-2"
    And the site "tagsite" has the catalogue of space and dragons, the user's tags on its works

  @ci
  Scenario: A work's page shows what the application knows, its tags worked out of the site's
    Then the page "https://tagsite.example/work/x1?from=list" is of the work "x1" of "tagsite", its fields marked after ".tags"
    And on the page of the work "x1" of "tagsite" the field "universe" is told by the key "standard:facet.universe"
    And on the page of the work "x1" of "tagsite" the field "pairing" is told by the key "tagsite:facet.pairing"
    And on the page of the work "x1" of "tagsite" the field "tags" is told by the key "standard:facet.tags"
    And the tags of the work "x1" of "tagsite" show:
      | tags                     | on its | as                                              |
      | the likeliest unanswered | page   | one of space, ships                             |
      | dragons                  | page   | offered, if at all                              |
      | given or offered         | page   | 3 at least                                      |
      | more, asked for          | page   | every one offered and more, the likeliest first |
      | suggested                | page   | of the site's fields, each named, of a chance   |
    And the tags of the work "w1" of "tagsite" show:
      | tags                | on its | as                                        |
      | the site's own      | screen | space, ships, magic, not to answer on     |
      | space               | screen | likely                                    |
      | magic               | screen | less likely than space and ships          |
      | magic               | screen | by its name, with its chance              |
      | space, ships, magic | screen | the site's, the model's offers after them |

  @ci
  Scenario: A work's tags offered by their groups: 3 at least of each, and "…" of a group its own
    # Of the lost fleet of starships, space and ships the likeliest: of all the tags at once the third offered would
    # be one of dragons and magic alone; of each group, both
    When the user sorts the tags of "tagsite":
      | tag   | group |
      | space | place |
      | ships | place |
    Then the tags of the work "x1" of "tagsite" show:
      | tags                       | on its | as                                             |
      | given or offered           | page   | 3 at least of each group, or every one of it   |
      | given or offered           | screen | 3 at least of each group, or every one of it   |
      | more of a group, asked for | page   | misc: of that group alone, the likeliest first |
    # Sorted back as they were: the other scenarios of the site see them of no group
    When the user sorts the tags of "tagsite":
      | tag   | group |
      | space | misc  |
      | ships | misc  |

  @ci
  Scenario: The work's tags answered on and added by their names, the site's word not
    Then saying the work "x1" of "tagsite" has the "tag" "space" is refused: the site's field "standard:facet.tag"
    When the user answers on the works of "tagsite":
      | work | field | value | answer |
      | x1   | tags  | space | yes    |
      | x1   | tags  | ships | no     |
    Then the tags of the work "x1" of "tagsite" show:
      | tags  | on its | as                          |
      | space | page   | said                        |
      | ships | page   | taken away, with its chance |
    When the user adds to the work "x1" of "tagsite" the tag named "MAGIC", a tag of that name, none made
    And the user answers on the works of "tagsite":
      | work | field | value  | answer |
      | x1   | tags  | Космос | yes    |
    Then the work "x1" of "tagsite" is said to have its tag "space" and the tags named "magic, Космос"
    And the tags of "tagsite" found by "mag" begin with the one named "magic", each once
    And the tags of "tagsite" found by "vessel" offer the entry "E2" of "fake"
    When the user adds to the work "x1" of "tagsite" the tag of the entry "E2" of "fake"
    Then that tag is named "Судно", bound to the entry "E2"
    And the tags of "tagsite" found by "vessel" offer no entry
    When the user adds to the work "x1" of "tagsite" the tag of the entry "E2" of "fake"
    And the user takes that tag back of the work "x1" of "tagsite" and off the entry "E2" of "fake"

  @ci
  Scenario: The expectation of a work explained part by part, the scorers compared
    When the user grades the works "s3, s4, s5, s6, s7, s8" of "tagsite" 5
    And the user grades the works "d3, d4, d5, d6, d7, d8" of "tagsite" 1
    And the user has the model of the grades of "tagbooks" fitted
    And the user has the worth of every part of the input of "tagbooks" measured
    Then the page of the models of "tagbooks" shows:
      | whole model's worth measured        | yes                |
      | parts' worth measured, among others | standard:facet.tag |
    And the expectation of the work "x1" of "tagsite" shows:
      | explained               | part by part, the strongest first |
      | part standard:facet.tag | by its values                     |
      | on its site's page      | by the parts alone                |
    And the expectation of the work "s3" of "tagsite" shows:
      | the model that had not seen it | being fitted |
    When the background has run
    Then the expectation of the work "s3" of "tagsite" shows:
      | the model that had not seen it | explaining it |
    And the expectation of the work "x1" of "tagsite" shows:
      | the model that had not seen it | none |
    # Pressed again while the first is under way: answered as it stands, not begun again
    When the user presses on the page of the models of "tagbooks":
      | press               | of     |
      | compare the scorers | grades |
      | compare the scorers | grades |
    And the background has run
    Then the page of the models of "tagbooks" shows the comparison of "the scorers of the grades":
      | begun at the press | yes                                                                                |
      | ended              | yes                                                                                |
      | grades measured on | some                                                                               |
      | plugins            | boosted-trees, factorization-machine, kernel-arccos, knn-cosine, pairwise-logistic |
      | every one          | measured                                                                           |
    # A tag two graded works now have: a feature the model kept does not know, the work told of as it is now
    When the user answers on the works of "tagsite":
      | work | field | value            | answer |
      | s4   | tags  | Совсем новый тег | yes    |
      | s3   | tags  | Совсем новый тег | yes    |
    Then the tags of the work "s3" of "tagsite" show:
      | tags             | on its | as          |
      | Совсем новый тег | page   | by its name |

  @ci
  Scenario: The series of a work as its works say it and as its page lists it
    Given the extension sends the works of "tagsite":
      | work | title   | tags  | annotation                   | pairings      | series    |
      | s1   | Space 1 | space | Starships cross the galaxy 1 | Pilot/Captain | Галактика |
      | s2   | Space 2 | space | Starships cross the galaxy 2 | Pilot/Captain | Галактика |
    When the user grades the work "s2" of "tagsite" 5
    Then the screen of the work "s1" of "tagsite" shows its series "Галактика" of the works "s1, s2"
    And the series of the work "s1" of "tagsite" shows the work "s2" graded 5
    Given the extension sends the works of "tagsite":
      | work | title   | tags  | annotation                   | pairings      |
      | s3   | Space 0 | space | Starships cross the galaxy 0 | Pilot/Captain |
    When the extension sends the page "https://tagsite.example/series/галактика": "Галактика|Starships.|s3,s2,s1"
    Then the screen of the work "s3" of "tagsite" shows its series of the works "s3, s2, s1" as its page, "Starships."
    When the extension sends the page "https://tagsite.example/series/галактика": "Галактика|Starships.|s3,s1"
    Then the screen of the work "s2" of "tagsite" shows no series
    And the screen of the work "s1" of "tagsite" shows its series "Галактика" of the works "s3, s1"
    And the page of the series of the work "s1" of "tagsite" is read as it is
    Given the extension sends the works of "tagsite":
      | work | title   | tags  | annotation                   | pairings      | series    |
      | s9   | Space 9 | space | Starships cross the galaxy 9 | Pilot/Captain | Галактика |
    Then the page of the series of the work "s9" of "tagsite" is to be visited again
    When the extension sends the page "https://tagsite.example/series/галактика": "Галактика|Starships.|s3,s1,s9"
    Then the page of the series of the work "s9" of "tagsite" is read as it is

  @ci
  Scenario: The cards of a list graded, a work found by the address of its page, a page of no work, a field of none
    When the user grades the work "s1" of "tagsite" 4
    Then the cards of the list "https://tagsite.example/list" of the links "/work/s1, /work/unknown, https://elsewhere.example/work/s2" are of "/work/s1" alone, graded 4
    And the works of "tagbooks" found for the link "https://tagsite.example/work/d3" are the work "d3" of "tagsite"
    And no work of "tagbooks" is found for "lost fl"
    And the page "https://tagsite.example/about" is of no work
    And the page "https://nowhere.example/" is of no site
    And saying the work "x1" of "tagsite" has the "nope" "x" is refused by the words "standard:error.noField"

  @ci
  Scenario: A work captured just now has its texts encoded and its chances and expectation made as its page is opened
    Given the user has the model of the grades of "tagbooks" fitted
    And the extension sends the works of "tagsite":
      | work | title   | tags  | annotation                                                     | pairings      |
      | n1   | New one | space | Starships cross the galaxy, pilots fight in orbit near planets | Pilot/Captain |
    When the page of the work "n1" of "tagsite" is opened
    Then the page and the screen of the work "n1" of "tagsite" give every tag a chance
    And the screen of the work "n1" of "tagsite" shows its expectation of the model kept, the model untouched
