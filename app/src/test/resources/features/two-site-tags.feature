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
    Then the tags of "alpha" found by "reefs" are the tag of the site's "reefs" of "beta" alone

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
    Then the tag of the site's "harbours" of "alpha" counts 2 works, 1 graded, 1 liked
    And the tag of the site's "harbours" of "alpha" counts of the site "alpha" 2 works, 1 graded, 1 liked
    And the tag of the site's "harbours" of "alpha" counts of the site "beta" 1 work, 1 graded, 1 liked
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
    When the user says the work "a3" of "alpha" has the tag of the site's "breakers" of "beta"
    And the user says the work "b3" of "beta" has not the tag of the site's "waves" of "alpha"
    And the user merges the tag of the site's "breakers" of "beta" into that of its "waves" of "alpha"
    And the tags are named and counted, as after the quiet
    Then the tag of the site's "waves" of "alpha" holds the site's tags "alpha:waves, beta:breakers"
    And the tag merged away is no more
    And the user's one word on the tags of the work "a3" of "alpha" is that it has the tag of its "waves" of "alpha"
    And the user's one word on the tags of the work "b3" of "beta" is that it has not the tag of its "waves" of "alpha"

  Scenario: The answers of a merge a stop left unmoved are moved on the start
    Given the site "alpha" has the works:
      | work | title   | tags    |
      | t4   | Anchors | anchors |
    And the site "beta" has the works:
      | work | title    | tags     |
      | t5   | Moorings | moorings |
    When the user says the work "t5" of "beta" has the tag of the site's "moorings" of "beta"
    And the tag of the site's "moorings" of "beta" is merged into that of its "anchors" of "alpha", the application stopping before the answers moved
    Then the user's one word on the tags of the work "t5" of "beta" is that it has the tag merged away
    When the tags start again
    Then the user's one word on the tags of the work "t5" of "beta" is that it has the tag of its "anchors" of "alpha"
    And no merge of the tags of "books" waits

  Scenario: A word on two tags refused leaves what was said of them as it was
    Given the site "alpha" has the works:
      | work | title    | tags     |
      | t1   | Fleet    | fleet    |
      | t2   | Frigates | frigates |
      | t3   | Gunboats | gunboats |
    And the user puts the tag "frigates" of "alpha" under its tag "fleet"
    And the user puts the tag "gunboats" of "alpha" under its tag "frigates"
    # And right under the fleet as well
    And the user puts the tag "gunboats" of "alpha" under its tag "fleet"
    # The fleet put under the gunboats: it is above them through the frigates
    Then putting the tag "fleet" of "alpha" under its tag "gunboats" is refused: it is above it
    And the tag "gunboats" of "alpha" is under its tag "fleet"

  Scenario: A tag under another through a third is marked so among the alike, and is said of the tags between
    Given the site "alpha" has the works:
      | work | title   | tags    |
      | a4   | Sailing | sailing |
      | a5   | Yachts  | yachts  |
      | a6   | Regatta | regatta |
    And the user puts the tag "yachts" of "alpha" under its tag "sailing"
    And the user puts the tag "regatta" of "alpha" under its tag "yachts"
    Then among the tags alike its "sailing" of "alpha", its "yachts" is child
    And among the tags alike its "sailing" of "alpha", its "regatta" is descendant
    And among the tags alike its "regatta" of "alpha", its "sailing" is ancestor
    And among the tags alike its "regatta" of "alpha", its "yachts" is parent
    And among the tags alike its "sailing" of "alpha" but the descendants and the ancestors, "regatta" is not, "yachts" is
    And saying its tag "sailing" of "alpha" is above its "regatta" through others is refused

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
