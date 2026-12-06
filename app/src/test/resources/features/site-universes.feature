@ci
Feature: The universes of a site's works: an entry of a catalogue, the site's fandoms
  An entry of the catalogue found by its button is made a universe whose characters are read: of the entries the
  catalogue says are in it, those of a character's class, or of a class or an entry the user keeps; a value to pick for
  any work. The site's fandoms are universes of their own, bound by name, merged, taken out and put under one another by
  the user. Of a site of its own ("universesite").

  Scenario: An entry found by the button made a universe with its characters, and works are linked to it
    Given the extension sends the page of the work "u1" of "universesite": "u1|Lone pilot|space|A pilot alone in orbit|"
    Then the universes found by "Space" are the entry "U1" alone
    When the user adds the universe "U1" of "fake"
    Then the universe "U1" of "fake" is of its entry alone, its characters read, 2 kept
    And the universes found by "space" are the entry "U1" of "fake" bound to the universe added of it
    And adding the universe "U1" of "fake" again gives the same universe
    And the character "C1" of the universe "U1" of "fake" is named "Pilot, The Pilot"
    # The statements the site asked of the catalogue came with the characters, and are kept
    And the character "C1" of the universe "U1" of "fake" is kept with its statement "P1": "Space Pilot", the universe with the property asked
    # The station is said to be in the universe, but a place: shown, not kept as a character
    And the universe "U1" of "fake" is said of 3 entries, its "S1" not kept, of the class "K2"
    And the class "K2" of the universe "U1" of "fake" is "place", not kept, of 1 entry
    # The user keeps the places of the universe, then leaves this one out by itself, then takes both words back
    When the user keeps the class "K2" of the universe "U1" of "fake"
    Then the universe "U1" of "fake" keeps 3 characters
    When the user leaves out the entry "S1" of the universe "U1" of "fake"
    Then the entry "S1" of the universe "U1" of "fake" is left out by the user's word
    And the universe "U1" of "fake" keeps 2 characters
    When the user takes back the word on the entry "S1" of the universe "U1" of "fake"
    And the user takes back the word on the class "K2" of the universe "U1" of "fake"
    # The words stay over a refresh of the universe
    And the user keeps the entry "S1" of the universe "U1" of "fake"
    And the user adds the universe "U1" of "fake"
    Then the entry "S1" of the universe "U1" of "fake" is kept
    When the user takes back the word on the entry "S1" of the universe "U1" of "fake"
    # Read again of its catalogue as the user presses for it: the universe as it is now
    And the user asks for the universe "U1" of "fake" anew
    Then the universe "U1" of "fake" keeps 2 characters
    And the universes like the universe "U1" of "fake" are other than it
    # A value to pick for any work, linked to none yet; linked, it names itself by its entry
    And the universe "U1" of "fake" is found by "space" to pick for a work of "universesite"
    When the user says the work "u1" of "universesite" is of the universe "U1" of "fake"
    Then the work "u1" of "universesite" has the universe "U1" of "fake" named "Space opera"
    # Its characters no more read: none kept is given to its works; read again, they are
    When the user reads the characters of the universe "U1" of "fake" no more
    Then the universe "U1" of "fake" reads no characters, keeps none
    When the user reads the characters of the universe "U1" of "fake" again
    Then the universe "U1" of "fake" keeps 2 characters
    # Unbound from its entry, the entry goes with its characters; the universe and its works' links stay
    When the user takes the universe "U1" of "fake" off its entry, confirmed
    Then the universe "U1" of "fake" is of no entry, the entry's characters gone
    And the work "u1" of "universesite" has the universe "U1" of "fake"

  Scenario: The site's fandoms are universes of their own, bound by name, merged and taken out by the user
    Given the extension sends the work "h1" of "universesite" of the fandom "hp" named "Hollow Wands"
    And the extension sends the work "h2" of "universesite" of the fandom "hp-movies" named "hollow wands"
    And the extension sends the work "h3" of "universesite" of the fandom "lotr" named "The Ring of Ashes"
    And the extension sends the work "h5" of "universesite" of the fandom "lotr" named "The Ring of Ashes"
    # Two fandoms of one name, any case, are one universe; drafted to their works at once, named by the fandom
    Then the universe of the fandom "hp-movies" of "universesite" is of the fandom "hp" of "universesite" too
    And the universe of the fandom "lotr" of "universesite" is not that of its fandom "hp"
    And the work "h1" of "universesite" is drafted the universe of the fandom "hp" by "Hollow Wands"
    And the work "h2" of "universesite" is drafted the universe of the fandom "hp" by "hollow wands"
    And the universe of the fandom "hp" of "universesite" is named "Hollow Wands"
    # The user's answer on one; merged into another, its fandoms and the answer are the other's
    When the user says the work "h3" of "universesite" is of the universe of the fandom "lotr" of "universesite"
    And the user merges the universe of the fandom "lotr" of "universesite" into the universe of the fandom "hp" of "universesite"
    Then the universe merged is listed no more
    And the universe of the fandom "lotr" of "universesite" is of its fandoms "hp, hp-movies, lotr"
    # A work of the fandom merged no answer was on drafted of the dictionary as it is; its document of the list written
    # anew by the change of the dictionary
    And the work "h5" of "universesite" is drafted the universe of the fandom "hp" by "The Ring of Ashes", not the one merged
    And the work "h5" of "universesite" is listed of the universe of the fandom "hp", not of the one merged
    And the work "h3" of "universesite" is said of the universe of the fandom "hp"
    # A site's fandom taken out is a universe of its own; put under another, its works are of the other too
    When the user takes the fandom "lotr" of "universesite" out to a universe of its own
    Then the universe taken out is named "The Ring of Ashes" at once, in the list too, found by a piece of its name and its value
    When the user puts the universe taken out under the universe of the fandom "hp" of "universesite"
    Then the universe taken out is under the universe of the fandom "hp" of "universesite" alone
    And the work "h3" of "universesite" is drafted the universe taken out and has the universe of the fandom "hp"
    # A word on the two in place of the word before
    When the user puts the universe of the fandom "hp" of "universesite" under the universe taken out
    Then the universe taken out is above the universe of the fandom "hp" of "universesite", under none
    # A site's fandom put down: a universe of its own under the one it leaves; one under its own descendants refused
    When the user takes the fandom "hp-movies" of "universesite" down to a universe of its own
    Then the universe of the fandom "hp-movies" of "universesite" is under the universe of the fandom "hp"
    And putting the universe taken out under the universe of the fandom "hp-movies" of "universesite" is refused: "universeAbove"
    When the user merges the universe of the fandom "hp-movies" of "universesite" into the universe of the fandom "hp" of "universesite"
    Then the universe of the fandom "hp-movies" of "universesite" is of the fandom "hp" of "universesite" too
    # A name of the user's over the site's
    When the user names the universe of the fandom "hp" of "universesite" "Мир Полых палочек"
    Then the universe of the fandom "hp" of "universesite" is named "Мир Полых палочек"
    When the user takes back the name of the universe of the fandom "hp" of "universesite"
    Then the universe of the fandom "hp" of "universesite" is named "Hollow Wands"
    # What the site says each fandom is of: none of a page that said nothing
    When the site "universesite" describes its fandom "hp" as "By the books of the hollow wands"
    And the site "universesite" describes its fandom "hp-movies" as ""
    Then the universe of the fandom "hp" of "universesite" tells its fandom "hp" "By the books of the hollow wands", its "hp-movies" nothing
    # An original work has no universe of its fandom
    When the extension sends the work "h4" of "universesite" of the fandom "originals" named "Originals"
    Then the work "h4" of "universesite" is drafted no universe
