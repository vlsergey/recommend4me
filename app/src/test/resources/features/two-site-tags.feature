Feature: The tags of two sites
  A tag named by the text itself on another site is found before the tags of this site that only hold it; a work of
  several items counts once in the statistics of its tag and of each site's tag; the tags of two sites, two till the
  user merges them, the user's answers on both moving to the one kept, in each site's database - on the start, of a
  merge a stop left unmoved -; a tag put under one it is above refused, what was said of them left as it was; a tag
  under another through a third marked so among the alike; a universe or a pairing named by a name the dictionary has
  not refused, never made a value. Of the sites "alpha" and "beta", the books.

  Scenario: A tag named by the text itself on another site comes before the tags of this site that only hold it
    Given the site "alpha" has the works:
      | work | title       | tags               |
      | r1   | Reefs       | reefs of the north |
      | r2   | Reefs again | reefs of the south |
    And the site "beta" has the works:
      | work | title | tags  |
      | r3   | Reefs | reefs |
    When the tags are named and counted, as after the quiet
    Then the tags to add to a work of "alpha" are found so:
      | searched | tag        | found |
      | reefs    | beta:reefs | first |

  Scenario: A work of several items counts once in the statistics of its tag and of each site's tag
    Given the site "alpha" has the works:
      | work | title                     | tags     |
      | h1   | The Harbour               | harbours |
      | h2   | The Harbour, a new upload | harbours |
    And the site "beta" has the works:
      | work | title       | tags     |
      | h3   | The Harbour | harbours |
    And the site "alpha" has the works:
      | work | title           | tags     |
      | h4   | Another harbour | harbours |
    # The tags of two sites are two till the user merges them
    When the user merges the tag of the site's "harbours" of "beta" into that of its "harbours" of "alpha"
    And the user says the work "h1" of "alpha" and the work "h2" of "alpha" of "books" are one work
    And the user says the work "h1" of "alpha" and the work "h3" of "beta" of "books" are one work
    And the user grades the work "h3" of "beta" 5
    And the tags are named and counted, as after the quiet
    Then the tag "harbours" of "alpha" shows:
      | works                     | 2                                    |
      | graded                    | 1                                    |
      | liked                     | 1                                    |
      | site's tag alpha:harbours | harbours, 2 works, 1 graded, 1 liked |
      | site's tag beta:harbours  | harbours, 1 work, 1 graded, 1 liked  |
    And the user takes back the grades of the works "h3" of "beta"

  Scenario: Tags of two sites merged: the user's answers on both move to the one kept, in each site's database
    Given the site "alpha" has the works:
      | work | title | tags  |
      | a2   | Waves | waves |
      | a3   | Calm  | calm  |
    And the site "beta" has the works:
      | work | title       | tags     |
      | b2   | Breakers    | breakers |
      | b3   | Still water | calm     |
    # The user's word on works of both sites: the one tag on one, the other on the other
    When the user answers on the works of "alpha":
      | work | field | value    | answer |
      | a3   | tags  | breakers | yes    |
    And the user answers on the works of "beta":
      | work | field | value | answer |
      | b3   | tags  | waves | no     |
    And the user opens the screen of the tag "breakers" of "beta"
    And the user merges the tag of the site's "breakers" of "beta" into that of its "waves" of "alpha"
    And the tags are named and counted, as after the quiet
    Then the tag "waves" of "alpha" shows:
      | site's tags | alpha:waves, beta:breakers |
    And the screen of the tag opened says there is no such tag
    And the user's words on the tags of the work "a3" of "alpha" are:
      | waves | yes |
    And the user's words on the tags of the work "b3" of "beta" are:
      | alpha:waves | no |

  Scenario: The answers of a merge a stop left unmoved are moved on the start
    Given the site "alpha" has the works:
      | work | title   | tags    |
      | t4   | Anchors | anchors |
    And the site "beta" has the works:
      | work | title    | tags     |
      | t5   | Moorings | moorings |
    When the user answers on the works of "beta":
      | work | field | value    | answer |
      | t5   | tags  | moorings | yes    |
    And the user opens the screen of the tag "moorings" of "beta"
    And the tag of the site's "moorings" of "beta" is merged into that of its "anchors" of "alpha", the application stopping before the answers moved
    Then the user's words on the tags of the work "t5" of "beta" are:
      | the tag opened | yes |
    When the tags start again
    Then the user's words on the tags of the work "t5" of "beta" are:
      | alpha:anchors | yes |
    And no merge of the tags of "books" waits

  Scenario: A word on two tags refused leaves what was said of them as it was
    Given the site "alpha" has the works:
      | work | title    | tags     |
      | t1   | Fleet    | fleet    |
      | t2   | Frigates | frigates |
      | t3   | Gunboats | gunboats |
    # The gunboats under the frigates, and right under the fleet as well
    And the user says on the screens of the tags of "alpha":
      | tag      | says     | what     |
      | fleet    | is above | frigates |
      | frigates | is above | gunboats |
      | fleet    | is above | gunboats |
    # The fleet put under the gunboats: it is above them through the frigates
    When the user says on the screens of the tags of "alpha":
      | tag      | says     | what  | refused  |
      | gunboats | is above | fleet | tagAbove |
    Then the tag "gunboats" of "alpha" shows:
      | above | fleet, frigates |

  Scenario: A tag under another through a third is marked so among the alike, and is said of the tags between
    Given the site "alpha" has the works:
      | work | title   | tags    |
      | a4   | Sailing | sailing |
      | a5   | Yachts  | yachts  |
      | a6   | Regatta | regatta |
    And the user says on the screens of the tags of "alpha":
      | tag     | says     | what    |
      | sailing | is above | yachts  |
      | yachts  | is above | regatta |
    Then the tags alike the tag "sailing" of "alpha" show:
      | tag     | as         | hidden               |
      | yachts  | child      |                      |
      | regatta | descendant |                      |
      | regatta | not listed | descendant, ancestor |
      | yachts  | child      | descendant, ancestor |
    And the tags alike the tag "regatta" of "alpha" show:
      | tag     | as       |
      | sailing | ancestor |
      | yachts  | parent   |
    When the user says on the screens of the tags of "alpha":
      | tag     | says                    | what    | refused    |
      | sailing | is above through others | regatta | tagThrough |

  Scenario: A universe or a pairing named by a name the dictionary has not is refused, never made a value
    Given the site "alpha" has the works:
      | work | title   | tags  |
      | n1   | Wizards | magic |
    Then adding to the work "n1" of "alpha" the "universe" named "Saga Nobody Wrote" is refused, no value of the dictionary
    And adding to the work "n1" of "alpha" the "pairings" named "Saga Nobody Wrote" is refused, no value of the dictionary
    And the user said nothing of the "universe" of the work "n1" of "alpha"
    And the user said nothing of the "pairings" of the work "n1" of "alpha"
    # A character may be named as the work names it
    When the user answers on the works of "alpha":
      | work | field      | value   | answer |
      | n1   | characters | Neville | yes    |
    Then the user's one word on the "characters" of the work "n1" of "alpha" is that it has "neville"
