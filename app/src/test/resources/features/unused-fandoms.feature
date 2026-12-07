Feature: A site's fandom no work has any more let go, one of works and no universe bound
  A site's fandom no work of its site has any more goes with its universe when the two are one to one, alone when the
  universe has a fandom of the same site of the same name that works have; one of a universe with another site's
  fandom stays, and so does one of a universe the user said anything of. A fandom works have that is bound to no
  universe — as a migration of a source's file keying the works anew leaves it — is bound in the queue as the fandoms
  of the works written are, or by the user at once; one of no work is refused.

  Scenario: A fandom no work has goes with its universe of it alone, never one of others or of the user's word
    Given the extension sends the works of "site":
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
    When the background lets go of the sites' fandoms no work has
    # Two keys of one name of no works, the universe's only: one fandom, gone with it. The twin of no works gone alone,
    # the universe staying with the key the work has. Of a universe with a fandom of another name, and of one the user
    # named: they stay
    Then the fandoms of "site" are of the universes:
      | fandom          | universe     |
      | uf-alone        | none         |
      | uf-pair         | none         |
      | section/uf-pair | none         |
      | uf-twin         | none         |
      | section/uf-twin | Twin         |
      | uf-shared       | Shared       |
      | uf-named        | Named        |
      | uf-other        | Other        |
    And the universe "Alone" shows:
      | fact   | value |
      | listed | no    |
    And the universe "Pair" shows:
      | fact   | value |
      | listed | no    |
    When the background lets go of the sites' fandoms no work has
    Then the fandoms of "site" are of the universes:
      | fandom          | universe |
      | uf-shared       | Shared   |
      | uf-named        | Named    |
      | section/uf-twin | Twin     |

  Scenario: A fandom works have that is bound to no universe is bound in the queue, the user binding it after
    Given the extension sends the works of "site":
      | work | fandoms               |
      | uf7  | uf-unbound:Incididunt |
      | uf8  | uf-target:Magna       |
    And the site's fandom "uf-unbound" of "site" is left of no universe
    When the background lets go of the sites' fandoms no work has
    And the background has run
    Then the fandoms of "site" are of the universes:
      | fandom     | universe |
      | uf-unbound | Unbound  |
      | uf-target  | Target   |
    When the user moves the fandoms of "site":
      | fandom     | to                      |
      | uf-unbound | fandom uf-target of site |
    Then the fandoms of "site" are of the universes:
      | fandom     | universe |
      | uf-unbound | Target   |
      | uf-target  | Target   |

  Scenario: A fandom works have that is bound to no universe is bound by the user at once, one of no work refused
    Given the extension sends the works of "site":
      | work | fandoms                |
      | uf9  | uf-unbound-now:Laboris |
      | uf10 | uf-goal:Aliquip        |
    And the site's fandom "uf-unbound-now" of "site" is left of no universe
    When the user moves the fandoms of "site":
      | fandom            | to                     | refused |
      | uf-unbound-now    | fandom uf-goal of site |         |
      | uf-no-work-has-it | fandom uf-goal of site | refused |
    Then the fandoms of "site" are of the universes:
      | fandom            | universe |
      | uf-unbound-now    | Goal     |
      | uf-goal           | Goal     |
      | uf-no-work-has-it | none     |
