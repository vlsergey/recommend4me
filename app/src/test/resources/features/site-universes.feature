@ci
Feature: The universes of a site's works: an entry of a catalogue, the site's fandoms
  An entry of the catalogue found by its button is made a universe whose characters are read: of the entries the
  catalogue says are in it, those of a character's class, or of a class or an entry the user keeps; a value to pick for
  any work. The site's fandoms are universes of their own, bound by name, merged, taken out and put under one another by
  the user. Of a site of its own ("universesite").

  Scenario: An entry found by the button made a universe with its characters, and works are linked to it
    Given the extension sends the works of "universesite":
      | work | title      | tags  | annotation             |
      | u1   | Lone pilot | space | A pilot alone in orbit |
    Then looking for the universes named "Space" finds:
      | catalogue | entry | name        |
      | fake      | U1    | Space opera |
    When the user adds the universe "U1" of "fake"
    Then looking for the universes named "space" finds:
      | catalogue | entry | name        | universe   |
      | fake      | U1    | Space opera | U1 of fake |
    # The station is said to be in the universe, but a place: shown, not kept as a character
    And the universe "U1 of fake" shows:
      | fact            | value   |
      | entries         | fake:U1 |
      | entries said    | 3       |
      | characters read | yes     |
      | characters kept | 2       |
    And the entry "U1" of "fake" shows its characters:
      | character | names            | classes | kept |
      | C2        | Captain          | K1      | yes  |
      | C1        | Pilot, The Pilot | K1      | yes  |
      | S1        | Station          | K2      | no   |
    And the entry "U1" of "fake" shows its classes:
      | class | name   | kept | entries |
      | K1    | person | yes  | 2       |
      | K2    | place  | no   | 1       |
    # Added again: the same universe
    When the user adds the universe "U1" of "fake"
    # The user keeps the places of the universe, then leaves this one out by itself, then takes both words back
    And the user answers on the entry "U1" of "fake":
      | class | character | answer |
      | K2    |           | keep   |
    Then the universe "U1 of fake" shows:
      | fact            | value |
      | characters kept | 3     |
    When the user answers on the entry "U1" of "fake":
      | class | character | answer    |
      |       | S1        | leave out |
    Then the entry "U1" of "fake" shows among its characters:
      | character | kept | user's word |
      | S1        | no   | left out    |
    And the universe "U1 of fake" shows:
      | fact            | value |
      | characters kept | 2     |
    # The words stay over a refresh of the universe
    When the user answers on the entry "U1" of "fake":
      | class | character | answer     |
      |       | S1        | taken back |
      | K2    |           | taken back |
      |       | S1        | keep       |
    And the user adds the universe "U1" of "fake"
    Then the entry "U1" of "fake" shows among its characters:
      | character | kept | user's word |
      | S1        | yes  | kept        |
    # Read again of its catalogue as the user presses for it: the universe as it is now
    When the user answers on the entry "U1" of "fake":
      | class | character | answer     |
      |       | S1        | taken back |
    And the user asks for the universe "U1 of fake" anew
    # A value to pick for any work, linked to none yet; linked, it names itself by its entry
    Then the universe "U1 of fake" shows:
      | fact                                  | value |
      | characters kept                       | 2     |
      | to pick for universesite by space     | yes   |
    And among the universes alike "U1 of fake":
      | universe   | relation   |
      | U1 of fake | not listed |
    When the user answers on the works "u1" of "universesite":
      | field    | value      | answer |
      | universe | U1 of fake | yes    |
    Then the work "u1" of "universesite" shows among its universe:
      | Space opera |
    # Its characters offered of those kept, at once as a class is kept or left out: the station, a place, of none
    Then the work "u1" of "universesite" offers more of its characters:
      | value   | offered |
      | fake:C1 | yes     |
      | fake:S1 | no      |
    When the user answers on the entry "U1" of "fake":
      | class | character | answer |
      | K2    |           | keep   |
    Then the work "u1" of "universesite" offers more of its characters:
      | value   | offered |
      | fake:S1 | yes     |
    When the user answers on the entry "U1" of "fake":
      | class | character | answer     |
      | K2    |           | taken back |
    Then the work "u1" of "universesite" offers more of its characters:
      | value   | offered |
      | fake:S1 | no      |
    # Its characters no more read: none kept is given to its works; read again, they are
    When the user turns the characters of the universe "U1 of fake" off
    Then the universe "U1 of fake" shows:
      | fact            | value |
      | characters read | no    |
      | characters kept | 0     |
    When the user turns the characters of the universe "U1 of fake" on
    Then the universe "U1 of fake" shows:
      | fact            | value |
      | characters kept | 2     |
    # Unbound from its entry, the entry goes with its characters; the universe and its works' links stay, nameless
    When the user takes the universe "U1 of fake" off its entry, confirmed
    Then the universe "U1 of fake" shows:
      | fact    | value |
      | entries | none  |
    And the entry "U1" of "fake" shows its characters:
      | character |
    And the work "u1" of "universesite" has of its universe:
      | what  | values     |
      | shown | U1 of fake |

  Scenario: The site's fandoms are universes of their own, bound by name, merged and taken out by the user
    Given the extension sends the works of "universesite":
      | work | fandoms                |
      | h1   | hp:Hollow Wands        |
      | h2   | hp-movies:hollow wands |
      | h3   | lotr:The Ring of Ashes |
      | h5   | lotr:The Ring of Ashes |
    # Two fandoms of one name, any case, are one universe; drafted to their works at once, named by the fandom
    Then the fandoms of "universesite" are of the universes:
      | fandom    | universe |
      | hp        | Wands    |
      | hp-movies | Wands    |
      | lotr      | Ashes    |
    And the universe "Wands" shows:
      | fact    | value                                     |
      | name    | Hollow Wands                              |
      | fandoms | hp of universesite, hp-movies of universesite |
    And the work "h1" of "universesite" shows its universe:
      | Hollow Wands | by Hollow Wands, likely |
    And the work "h2" of "universesite" shows its universe:
      | Hollow Wands | by hollow wands, likely |
    # The user's answer on one; merged into another, its fandoms and the answer are the other's
    When the user answers on the works "h3" of "universesite":
      | field    | value                       | answer |
      | universe | fandom lotr of universesite | yes    |
    And the user relates the universes:
      | universe                    | relation    | other                     |
      | fandom lotr of universesite | merged into | fandom hp of universesite |
    Then the universe "Ashes" shows:
      | fact   | value |
      | listed | no    |
    And the universe "fandom lotr of universesite" shows:
      | fact    | value                                                          |
      | fandoms | hp of universesite, hp-movies of universesite, lotr of universesite |
    # A work of the fandom merged no answer was on drafted of the dictionary as it is; its document of the list written
    # anew by the change of the dictionary, in the background
    And the work "h5" of "universesite" shows its universe:
      | Hollow Wands | by The Ring of Ashes, likely |
    And the work "h3" of "universesite" shows among its universe:
      | Hollow Wands | confirmed |
    When the background has run
    Then the list of the works of "universesite", a value of a field shown alone, lists:
      | field    | value                     | work | listed |
      | universe | fandom hp of universesite | h5   | yes    |
    # A site's fandom taken out is a universe of its own, named at once — in the list too, found by a piece of its name
    # and by its value; put under another, its works are of the other too; the one it leaves named anew of the fandoms
    # left, in the background
    When the user moves the fandoms of "universesite":
      | fandom | to                    |
      | lotr   | a universe of its own |
    Then the universe "fandom lotr of universesite" shows:
      | fact                     | value             |
      | name                     | The Ring of Ashes |
      | name in the list         | The Ring of Ashes |
      | found by HE RING OF ASHES | yes              |
      | listed                   | yes               |
    When the user relates the universes:
      | universe                    | relation | other                     |
      | fandom lotr of universesite | under    | fandom hp of universesite |
    Then the universe "fandom lotr of universesite" shows:
      | fact  | value                     |
      | under | fandom hp of universesite |
    When the background has run
    Then the work "h3" of "universesite" shows among its universe:
      | The Ring of Ashes | by The Ring of Ashes |
    And the work "h3" of "universesite" shows among its universe:
      | Hollow Wands |
    # A word on the two in place of the word before
    When the user relates the universes:
      | universe                  | relation | other                       |
      | fandom hp of universesite | under    | fandom lotr of universesite |
    Then the universe "fandom lotr of universesite" shows:
      | fact  | value                     |
      | above | fandom hp of universesite |
      | under | none                      |
    # A site's fandom put down: a universe of its own under the one it leaves; one under its own descendants refused
    When the user moves the fandoms of "universesite":
      | fandom    | to                                         |
      | hp-movies | a universe of its own, under the one it leaves |
    Then the universe "fandom hp-movies of universesite" shows:
      | fact  | value                     |
      | under | fandom hp of universesite |
    When the user relates the universes:
      | universe                    | relation | other                            | refused       |
      | fandom lotr of universesite | under    | fandom hp-movies of universesite | universeAbove |
    And the user relates the universes:
      | universe                         | relation    | other                     |
      | fandom hp-movies of universesite | merged into | fandom hp of universesite |
    Then the universe "fandom hp-movies of universesite" shows:
      | fact    | value                                     |
      | fandoms | hp of universesite, hp-movies of universesite |
    # A name of the user's over the site's
    When the user names the universe "fandom hp of universesite" "Мир Полых палочек"
    Then the universe "fandom hp of universesite" shows:
      | fact | value             |
      | name | Мир Полых палочек |
    When the user names the universe "fandom hp of universesite" ""
    Then the universe "fandom hp of universesite" shows:
      | fact | value        |
      | name | Hollow Wands |
    # What the site says each fandom is of: none of a page that said nothing
    When the site "universesite" tells of its fandoms:
      | fandom    | description                      |
      | hp        | By the books of the hollow wands |
      | hp-movies |                                  |
    Then the universe "fandom hp of universesite" shows:
      | fact                            | value                            |
      | description of the fandom hp        | By the books of the hollow wands |
      | description of the fandom hp-movies | none                             |
    # An original work has no universe of its fandom
    When the extension sends the works of "universesite":
      | work | fandoms             |
      | h4   | originals:Originals |
    Then the work "h4" of "universesite" has of its universe:
      | what    | values |
      | drafted | none   |
