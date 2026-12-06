Feature: A site's fandom no work has any more let go, one of works and no universe bound
  A site's fandom no work of its site has any more goes with its universe when the two are one to one, alone when the
  universe has a fandom of the same site of the same name that works have; one of a universe with another site's
  fandom stays, and so does one of a universe the user said anything of. A fandom works have that is bound to no
  universe — as a migration of a source's file keying the works anew leaves it — is bound in the queue as the fandoms
  of the works written are, or by the user at once; one of no work is refused.

  Scenario: A fandom no work has goes with its universe of it alone, never one of others or of the user's word
    Given the extension sends the work "uf1" of "site" of the fandom "uf-alone" named "Lorem Ipsum"
    And the extension sends the work "uf2" of "site" of the fandom "uf-shared" named "Dolor"
    And the extension sends the work "uf3" of "site" of the fandom "uf-shared-too" named "Adipiscing"
    And the extension sends the work "uf4" of "site" of the fandom "uf-named" named "Sit Amet"
    And the extension sends the work "uf5" of "site" of the fandom "uf-twin" named "Elit"
    And the extension sends the work "uf6" of "site" of the fandom "uf-pair" named "Sed Do"
    And the extension sends the work "uf6" of "site" of the fandom "section/uf-pair" named "Sed Do"
    # Bound by the user to a universe of a fandom of another name
    When the user binds the site's fandom "uf-shared-too" of "site" to the universe of its "uf-shared"
    Then the site's fandom "uf-shared-too" of "site" is of the universe of its "uf-shared"
    Given the user names the universe of the site's fandom "uf-named" of "site" "Sit"
    # The works give their fandoms up for others
    When the extension sends the work "uf1" of "site" of the fandom "uf-other" named "Consectetur"
    And the extension sends the work "uf2" of "site" of the fandom "uf-other" named "Consectetur"
    And the extension sends the work "uf4" of "site" of the fandom "uf-other" named "Consectetur"
    And the extension sends the work "uf6" of "site" of the fandom "uf-other" named "Consectetur"
    # A work's fandom given another key of the same name: of the same universe, the old key's twin
    And the extension sends the work "uf5" of "site" of the fandom "section/uf-twin" named "Elit"
    Then the site's fandom "section/uf-pair" of "site" is of the universe of its "uf-pair"
    And the site's fandom "section/uf-twin" of "site" is of the universe of its "uf-twin"
    And the universe of the site's fandom "uf-alone" of "site" is noted
    And the universe of the site's fandom "uf-pair" of "site" is noted
    And the universe of the site's fandom "section/uf-twin" of "site" is noted
    And the universe of the site's fandom "uf-shared" of "site" is noted
    And the universe of the site's fandom "uf-named" of "site" is noted
    When the queue lets go of the sites' fandoms no work has
    Then the site's fandom "uf-alone" of "site" is of no universe
    And the universe noted of the site's fandom "uf-alone" is gone
    # Two keys of one name of no works, the universe's only: one fandom, gone with it
    And the site's fandom "uf-pair" of "site" is of no universe
    And the site's fandom "section/uf-pair" of "site" is of no universe
    And the universe noted of the site's fandom "uf-pair" is gone
    # The twin of no works gone alone, the universe staying with the key the work has
    And the site's fandom "uf-twin" of "site" is of no universe
    And the site's fandom "section/uf-twin" of "site" is of the universe noted of it
    # Of a universe with a fandom of another name, and of one the user named: they stay
    And the site's fandom "uf-shared" of "site" is of the universe noted of it
    And the site's fandom "uf-named" of "site" is of the universe noted of it
    And the site's fandom "uf-other" of "site" is of a universe
    When the queue lets go of the sites' fandoms no work has
    Then the site's fandom "uf-shared" of "site" is of the universe noted of it
    And the site's fandom "uf-named" of "site" is of the universe noted of it
    And the site's fandom "section/uf-twin" of "site" is of the universe noted of it

  Scenario: A fandom works have that is bound to no universe is bound in the queue, the user binding it after
    Given the extension sends the work "uf7" of "site" of the fandom "uf-unbound" named "Incididunt"
    And the extension sends the work "uf8" of "site" of the fandom "uf-target" named "Magna"
    And the site's fandom "uf-unbound" of "site" is left of no universe
    When the queue lets go of the sites' fandoms no work has
    And the background has run
    Then the site's fandoms "uf-unbound" and "uf-target" of "site" are of two universes, noted
    When the user binds the site's fandom "uf-unbound" of "site" to the universe of its "uf-target"
    Then the site's fandom "uf-unbound" of "site" is of the universe of its "uf-target"

  Scenario: A fandom works have that is bound to no universe is bound by the user at once, one of no work refused
    Given the extension sends the work "uf9" of "site" of the fandom "uf-unbound-now" named "Laboris"
    And the extension sends the work "uf10" of "site" of the fandom "uf-goal" named "Aliquip"
    And the site's fandom "uf-unbound-now" of "site" is left of no universe
    When the user binds the site's fandom "uf-unbound-now" of "site" to the universe of its "uf-goal"
    Then the site's fandom "uf-unbound-now" of "site" is of the universe of its "uf-goal"
    And binding the site's fandom "uf-no-work-has-it" of "site" to the universe of its "uf-goal" is refused
    And the site's fandom "uf-no-work-has-it" of "site" is of no universe
