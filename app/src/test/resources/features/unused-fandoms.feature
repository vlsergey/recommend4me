@ci
Feature: A site's fandom no work has any more let go
  A site's fandom no work of its site has any more goes with its universe when the two are one to one, alone when the
  universe has a fandom of the same site of the same name that works have; one of a universe with another site's
  fandom stays, and so does one of a universe the user said anything of, one a tag is of and one an AI agent knows facts
  of or keeps a note of — let go in the background after the works are written. A fandom of works is moved by the user at once; one of no work is refused.

  Scenario: A fandom no work has goes with its universe of it alone, never one of others or of the user's word
    # A tag made of a universe; a universe an agent knows of; one it keeps a note of
    Given the extension sends the works of "site":
      | work | tags  | fandoms             |
      | uf7  | uftag | uf-tagged:Tempor    |
      | uf8  |       | uf-known:Incididunt |
      | uf12 |       | uf-noted:Labore     |
    And the background has run
    And the user sorts the tags of "site":
      | tag   | universe                 |
      | uftag | fandom uf-tagged of site |
    And an agent knows of the universe "fandom uf-known of site":
      | group        | name           | ordinal | when |
      | canon-events | The first rain | 1       |      |
    And an agent notes of the dictionary of "site":
      | universe                | text                       |
      | fandom uf-noted of site | A town where it always rains |
    And the extension sends the works of "site":
      | work | fandoms                  |
      | uf1  | uf-alone:Lorem Ipsum     |
      | uf2  | uf-shared:Dolor          |
      | uf3  | uf-shared-too:Adipiscing |
      | uf4  | uf-named:Sit Amet        |
      | uf5  | uf-twin:Elit             |
      | uf6  | uf-pair:Sed Do           |
      | uf6  | section/uf-pair:Sed Do   |
    # Bound by the user to a universe of a fandom of another name; another named by the user
    When the user moves the fandoms of "site":
      | fandom        | to                        |
      | uf-shared-too | fandom uf-shared of site |
    And the user names the universe "fandom uf-named of site" "Sit"
    # The works give their fandoms up for others
    And the extension sends the works of "site":
      | work | fandoms              |
      | uf1  | uf-other:Consectetur |
      | uf2  | uf-other:Consectetur |
      | uf4  | uf-other:Consectetur |
      | uf6  | uf-other:Consectetur |
      | uf7  | uf-other:Consectetur |
      | uf8  | uf-other:Consectetur |
      | uf12 | uf-other:Consectetur |
    # A work's fandom given another key of the same name: of the same universe, the old key's twin
    And the extension sends the works of "site":
      | work | fandoms              |
      | uf5  | section/uf-twin:Elit |
    Then the fandoms of "site" are of the universes:
      | fandom          | universe |
      | uf-alone        | Alone    |
      | uf-pair         | Pair     |
      | section/uf-pair | Pair     |
      | uf-twin         | Twin     |
      | section/uf-twin | Twin     |
      | uf-shared       | Shared   |
      | uf-shared-too   | Shared   |
      | uf-named        | Named    |
      | uf-tagged       | Tagged   |
      | uf-known        | Known    |
      | uf-noted        | Noted    |
    When the background has run
    # Two keys of one name of no works, the universe's only: one fandom, gone with it. The twin of no works gone alone,
    # the universe staying with the key the work has. Of a universe with a fandom of another name, and of one the user
    # named, of one a tag is of, of one an agent knows of or keeps a note of: they stay
    Then the fandoms of "site" are of the universes:
      | fandom          | universe     |
      | uf-alone        | none         |
      | uf-pair         | none         |
      | section/uf-pair | none         |
      | uf-twin         | none         |
      | section/uf-twin | Twin         |
      | uf-shared       | Shared       |
      | uf-named        | Named        |
      | uf-tagged       | Tagged       |
      | uf-known        | Known        |
      | uf-noted        | Noted        |
      | uf-other        | Other        |
    And the universe "Alone" shows:
      | fact   | value |
      | listed | no    |
    And the universe "Pair" shows:
      | fact   | value |
      | listed | no    |
    # Let go of again after other works are written: those staying stay
    When the extension sends the works of "site":
      | work | fandoms              |
      | uf11 | uf-other:Consectetur |
    And the background has run
    Then the fandoms of "site" are of the universes:
      | fandom          | universe |
      | uf-shared       | Shared   |
      | uf-named        | Named    |
      | section/uf-twin | Twin     |

  Scenario: A fandom of works is moved by the user to another universe at once, one of no work refused
    Given the extension sends the works of "site":
      | work | fandoms                |
      | uf9  | uf-unbound-now:Laboris |
      | uf10 | uf-goal:Aliquip        |
    When the user moves the fandoms of "site":
      | fandom            | to                     | refused |
      | uf-unbound-now    | fandom uf-goal of site |         |
      | uf-no-work-has-it | fandom uf-goal of site | refused |
    Then the fandoms of "site" are of the universes:
      | fandom            | universe |
      | uf-unbound-now    | Goal     |
      | uf-goal           | Goal     |
      | uf-no-work-has-it | none     |
