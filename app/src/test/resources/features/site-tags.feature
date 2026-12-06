Feature: The site's tags as the application's own
  A site's tags are bound to normalized tags the user merges, names, binds to the entries of a catalogue, ignores, puts
  above and under one another, as the catalogue offers or not; a tag the user makes up on a work; a tag that keeps its
  works out. Of the site "site", the books, its catalogue "fake": E1 a hull, E2 a vessel, E3 a craft, E4 a sail, E6 a
  keel, E7 a dinghy. Every scenario of tags of its own.

  Scenario: Every site's tag bound to a tag of its own name, a synonym the site names bound to the same tag
    # A synonym the site names of its tag before any work has it: kept, bound once the tag is
    Given the extension sends the page "https://site.example/synonyms/cargo": "Freight"
    Then the site's tag "freight" of "site" is bound to no tag
    Given the extension sends the works of "site":
      | work | title    | tags        | annotation                              |
      | t1   | Hull one | hulls,cargo | Ships carry cargo between stations      |
      | t2   | Hull two | starhulls   | Freighters carry cargo between stations |
    Then the site's tags "hulls, starhulls, cargo" of "site" are bound each to a tag of its own
    And the site's tag "freight" of "site" is bound to the tag of its "cargo"
    # One named of a tag bound already: at once
    When the extension sends the page "https://site.example/synonyms/cargo": "Freight, Shipment"
    Then the site's tag "shipment" of "site" is bound to the tag of its "cargo"
    When the tags of "site" are counted and their vectors made, as the background does
    Then the tag of the site's "cargo" of "site" holds of the site its tags, named and counted: "cargo: Cargo, 1; freight: Freight, 0; shipment: Shipment, 0"
    And the tags found by "shipment" include the tag of the site's "cargo" of "site"

  Scenario: Two tags merged: the other's site's tags and links the kept one's, named by the liked work, then by the user
    Given the extension sends the works of "site":
      | work | title      | tags            | annotation                              |
      | t1   | Hull one   | hulls,cargo     | Ships carry cargo between stations      |
      | t2   | Hull two   | starhulls       | Freighters carry cargo between stations |
      | t3   | Hull three | hulls           | A hull breach in deep space             |
      | t4   | Hull four  | hulls,starhulls | Two hulls docked in deep space          |
      | t30  | Dory one   | dories          | A dory rowed at sea                     |
    And the user answers on the works of "site":
      | work | field | value     | answer |
      | t3   | tags  | starhulls | yes    |
    And the user grades the work "t2" of "site" 5
    And the tags of "site" are counted and their vectors made, as the background does
    When the background has run
    # Offered alike, nothing merged by itself
    Then among the tags alike its "hulls" of "site" searched by "hull", its "starhulls" is listed, of its own site's tags "hulls" alone
    And the tag of the site's "hulls" of "site" holds the site's tags "site:hulls"
    When the user relates to the tag "starhulls" of "site" its "cargo" as parent
    And the user relates to the tag "starhulls" of "site" its "dories" as different
    And the user merges the tag of the site's "starhulls" of "site" into that of its "hulls" of "site"
    And the tags are named and counted, as after the quiet
    # Each site's tag with its own works: the work with both counted in both, once in the tag
    Then the tag of the site's "hulls" of "site" counts 4 works, of its site's tags "hulls: 3, starhulls: 2"
    And the site's tag "starhulls" of "site" is bound to the tag of its "hulls"
    And the tag merged away is no more
    And the tag "hulls" of "site" is under its tag "cargo"
    And among the tags alike its "hulls" of "site", its "dories" is different
    When the user relates to the tag "hulls" of "site" its "cargo" as none
    And the user relates to the tag "hulls" of "site" its "dories" as none
    # Named by the name of the liked work: t2, graded 5, has "Starhulls"; its names in the order the name is chosen by
    Then the tag of the site's "hulls" of "site" is named "Starhulls" by "LIKED", its names "Starhulls, Hulls"
    And the user's one word on the tags of the work "t3" of "site" is that it has the tag of its "hulls" of "site"
    When the user names the tag of the site's "hulls" of "site" "Корпуса"
    Then the tag of the site's "hulls" of "site" is named "Корпуса" by "EXPLICIT", its names "Starhulls, Hulls"
    And the work "t3" of "site" shows the tag of its "hulls" named "Корпуса"
    And the tags of "site" found by "starhull" begin with the tag of its "hulls" named "Корпуса", it once
    When the user takes back the name of the tag of the site's "hulls" of "site"
    Then the tag of the site's "hulls" of "site" is named by "LIKED"

  Scenario: A tag bound to an entry of a catalogue: named by its label, found by any of its names, filtered by its source
    Given the extension sends the works of "site":
      | work | title       | tags    | annotation            |
      | t5   | Plating one | plating | The plating of a hull |
    Then the entries of the catalogues found by "hull" are "E1" of "fake", of no tag
    When the user binds the tag of the site's "plating" of "site" to the entry "E1" of "fake"
    Then the tag of the site's "plating" of "site" is named by "CATALOGUE"
    And the tag of the site's "plating" of "site" is bound to the entries "E1", named "Корпус"
    And the tag of the site's "plating" of "site" is bound to the entry "E1" named "Hull, Корпус, Ship hull"
    And the entries of the catalogues found by "E1" are of the tag of the site's "plating" of "site" named "Корпус"
    And the tags found by "ship hull" include the tag of the site's "plating" of "site"
    And the tags of the catalogue "fake" are the tag of the site's "plating" of "site" alone, of the sources "site, fake" among others
    And the tags of the site "site" bound to no entry of "fake" are without the tag of its "plating"
    And the tags of the site "site" include the tag of its "plating"
    When the user unbinds the tag of the site's "plating" of "site" from the entry "E1" of "fake"

  Scenario: A tag ignored is kept with its work, never read by the model, never offered to mark
    Given the extension sends the works of "site":
      | work | title       | tags    | annotation           |
      | t6   | Rigging one | rigging | The ropes of a ship  |
      | t7   | Rigging two | ropes   | More ropes of a ship |
    And the user answers on the works of "site":
      | work | field | value   | answer |
      | t6   | tags  | rigging | yes    |
    And the tags of "site" are counted and their vectors made, as the background does
    Then the model of the grades reads of the work "t6" of "site" its tag "rigging"
    When the user ignores the tag of the site's "rigging" of "site"
    Then the tags ignored are the tag of the site's "rigging" of "site" alone
    And the model of the grades reads not of the work "t6" of "site" its tag "rigging"
    And the work "t6" of "site" shows the tag of its "rigging"
    And the more tags of the work "t7" of "site" offer not the tag of its "rigging"
    And the more values of the field "no-such" of the work "t7" of "site" are refused: no such field
    And the tags of "site" to add found by "rigging" or listed are without the tag of its "rigging"
    When the user takes back that the tag of the site's "rigging" of "site" is ignored
    Then the tags of "site" to add found by "rigging" include the tag of its "rigging"
    And the model of the grades reads of the work "t6" of "site" its tag "rigging"

  Scenario: A second entry besides: the first still names the tag, every one describes it; unbound, the sites name it
    Given the extension sends the works of "site":
      | work | title       | tags    | annotation            |
      | t5   | Plating one | plating | The plating of a hull |
    And the site "site" describes its tag "plating" as "The plating of ships"
    When the user binds the tag of the site's "plating" of "site" to the entry "E1" of "fake"
    And the user binds the tag of the site's "plating" of "site" to the entry "E2" of "fake"
    Then the tag of the site's "plating" of "site" is bound to the entries "E1, E2", named "Корпус"
    And the tag of the site's "plating" of "site" is described "site: The plating of ships; fake: the body of a ship; fake: a ship"
    # The user's own name over the entry's
    When the user names the tag of the site's "plating" of "site" "Обшивка"
    Then the tag of the site's "plating" of "site" is named by "EXPLICIT"
    When the user takes back the name of the tag of the site's "plating" of "site"
    And the user unbinds the tag of the site's "plating" of "site" from the entry "E1" of "fake"
    Then the tag of the site's "plating" of "site" is bound to the entries "E2", named "Судно"
    When the user unbinds the tag of the site's "plating" of "site" from the entry "E2" of "fake"
    Then the tag of the site's "plating" of "site" is bound to no entry, named by the sites

  Scenario: A hull a kind of vessel in the catalogue: the vessel's tag offered above the hull's till said so
    Given the extension sends the works of "site":
      | work | title       | tags    | annotation            |
      | t5   | Plating one | plating | The plating of a hull |
      | t8   | Vessel one  | vessels | A vessel at sea       |
    When the user binds the tag of the site's "plating" of "site" to the entry "E1" of "fake"
    And the user binds the tag of the site's "vessels" of "site" to the entry "E2" of "fake"
    Then the tag of the site's "plating" of "site" is offered under its "vessels" by the catalogue, by the path "Корпус, Судно"
    And the tag of the site's "vessels" of "site" is offered above its "plating" by the catalogue
    # Read again from the card: the same entries, the same offer
    And the entries of the tag of the site's "plating" of "site" read again are "E1"
    And the offer of the tags' graph is one: its tag "plating" of "site" under its "vessels", by the path "Корпус, Судно"
    # Said: offered no more
    When the user relates to the tag "plating" of "site" its "vessels" as parent
    Then the tag of the site's "plating" of "site" is offered nothing by the catalogue
    When the user relates to the tag "plating" of "site" its "vessels" as none
    # Said through a tag between them: offered no more
    Given the extension sends the works of "site":
      | work | title    | tags  | annotation         |
      | t9   | Keel one | keels | The keel of a hull |
    When the user relates to the tag "plating" of "site" its "keels" as parent
    And the user relates to the tag "keels" of "site" its "vessels" as parent
    Then the tag of the site's "plating" of "site" is offered nothing by the catalogue
    And the tag of the site's "vessels" of "site" is offered nothing by the catalogue
    When the user relates to the tag "keels" of "site" its "vessels" as none
    And the user relates to the tag "plating" of "site" its "keels" as none
    # A tag of the craft, two kinds up from the hull: offered above the vessel's, never over its head above the hull's
    Given the extension sends the works of "site":
      | work | title     | tags   | annotation          |
      | t10  | Craft one | crafts | A craft of the void |
    When the user binds the tag of the site's "crafts" of "site" to the entry "E3" of "fake"
    Then the offers of the tags' graph of "site" to link are "plating under vessels; vessels under crafts"
    When the user unbinds the tag of the site's "crafts" of "site" from the entry "E3" of "fake"
    # Bound while the catalogue is silent of what the entry is a kind of: read as the application starts again
    Given the extension sends the works of "site":
      | work | title      | tags     | annotation            |
      | t11  | Dinghy one | dinghies | A dinghy towed astern |
    When the user binds the tag of the site's "dinghies" of "site" to the entry "E7" of "fake" while the catalogue is silent of what it is a kind of
    Then the tag of the site's "dinghies" of "site" is offered nothing by the catalogue
    When the tags start again
    And the background has run
    Then the tag of the site's "dinghies" of "site" is offered under its "vessels" by the catalogue
    When the user unbinds the tag of the site's "dinghies" of "site" from the entry "E7" of "fake"
    And the user unbinds the tag of the site's "plating" of "site" from the entry "E1" of "fake"
    And the user unbinds the tag of the site's "vessels" of "site" from the entry "E2" of "fake"

  Scenario: A hull and a sail kinds of craft: a new tag of it offered above both and made, or a tag of its name bound
    Given the extension sends the works of "site":
      | work | title       | tags    | annotation            |
      | t5   | Plating one | plating | The plating of a hull |
      | t12  | Sail one    | sails   | A sail in the wind    |
    When the user binds the tag of the site's "plating" of "site" to the entry "E1" of "fake"
    And the user binds the tag of the site's "sails" of "site" to the entry "E4" of "fake"
    Then the offer of the tags' graph is a new tag of the entry "E3" above its tags "plating, sails" of "site"
    # Said too general: still listed, as rejected - the screen hides it unless asked - and taken back
    When the user says the entry "E3" of "fake" is too general
    Then the offers of the tags' graph are rejected
    When the user takes back that the entry "E3" of "fake" is too general
    Then the offers of the tags' graph are open
    When the user takes the offer of the tags' graph
    Then the tag made is named "Аппарат", above its tags "plating, sails" of "site", bound to the entry "E3"
    And the tags' graph offers nothing
    # A tag of the entry's name there already, bound to it not: that tag offered above both, not a new one
    When the user takes the tag made off its tags "plating, sails" of "site" and its entry "E3"
    And the user names the tag made "Аппарат"
    Then the offer of the tags' graph is the tag made to bind above its tags "plating, sails" of "site"
    When the user takes the offer of the tags' graph
    Then the tag made is named "Аппарат", above its tags "plating, sails" of "site", bound to the entry "E3"
    # The hull put under the sail too: right under the craft over the sail's head - offered to be taken away
    When the user relates to the tag "plating" of "site" its "sails" as parent
    Then the tags' graph offers to unlink its tag "plating" of "site" from its "sails" over the head of the tag made
    When the user relates to the tag "plating" of "site" its "sails" as none
    And the user takes the tag made off its tags "plating, sails" of "site" and its entry "E3"
    And the user unbinds the tag of the site's "plating" of "site" from the entry "E1" of "fake"
    And the user unbinds the tag of the site's "sails" of "site" from the entry "E4" of "fake"

  Scenario: An entry said too general offers nothing above it; nothing offered above what a tag above holds already
    Given the extension sends the works of "site":
      | work | title       | tags    | annotation            |
      | t5   | Plating one | plating | The plating of a hull |
      | t12  | Sail one    | sails   | A sail in the wind    |
      | t9   | Keel one    | keels   | The keel of a hull    |
    When the user binds the tag of the site's "plating" of "site" to the entry "E1" of "fake"
    And the user binds the tag of the site's "sails" of "site" to the entry "E4" of "fake"
    Then the new tags offered above are of the entries "E3"
    # A vessel said too general: the craft, more general still, offered above the hull and the sail no more
    When the user says the entry "E2" of "fake" is too general
    Then the new tags offered above are of the entries "none"
    When the user takes back that the entry "E2" of "fake" is too general
    Then the new tags offered above are of the entries "E3"
    # A hull and a keel meet at the vessel: offered above them
    When the user unbinds the tag of the site's "sails" of "site" from the entry "E4" of "fake"
    And the user binds the tag of the site's "sails" of "site" to the entry "E6" of "fake"
    Then the new tag offered above is of the entry "E2" above its tags "plating, sails" of "site"
    # The keels' tag of a keel too: the three meet at the vessel, offered above them all, once
    When the user binds the tag of the site's "keels" of "site" to the entry "E6" of "fake"
    Then the new tag offered above is of the entry "E2" above its tags "plating, sails, keels" of "site"
    When the user unbinds the tag of the site's "keels" of "site" from the entry "E6" of "fake"
    # Not once the craft, above the vessel, is above the two already: the vessel would say nothing the craft does not
    And the user makes a tag of the entry "E3" of "fake" above its tags "plating, sails" of "site"
    Then the new tags offered above are of the entries "none"
    When the user takes the tag made off its tags "plating, sails" of "site" and its entry "E3"
    And the user unbinds the tag of the site's "plating" of "site" from the entry "E1" of "fake"
    And the user unbinds the tag of the site's "sails" of "site" from the entry "E6" of "fake"

  Scenario: A site's tag taken out of a merged tag to a new tag of its own, the answer staying with the tag
    Given the extension sends the works of "site":
      | work | title      | tags            | annotation           |
      | t13  | Mast one   | masts           | A mast of a ship     |
      | t14  | Mast two   | starmasts       | A mast of a starship |
      | t15  | Mast three | masts,starmasts | Two masts of a ship  |
    And the user answers on the works of "site":
      | work | field | value | answer |
      | t13  | tags  | masts | yes    |
    When the user merges the tag of the site's "starmasts" of "site" into that of its "masts" of "site"
    And the tags of "site" are counted and their vectors made, as the background does
    Then among the tags alike its "masts" of "site", its site's tags "masts, starmasts" are merged rows
    When the user takes the site's tag "starmasts" of "site" out of its tag to a new one
    And the tags are named and counted, as after the quiet
    Then the tag of the site's "starmasts" of "site" counts 2 works, 0 graded, 0 liked
    And the tag of the site's "masts" of "site" holds the site's tags "site:masts"
    And the user's one word on the tags of the work "t13" of "site" is that it has the tag of its "masts" of "site"
    And among the tags alike its "masts" of "site", its "starmasts" is none

  Scenario: A tag told apart stays among the alike, marked; the rows of a relation hidden, a page at a time, searched for
    Given the extension sends the works of "site":
      | work | title   | tags    | annotation         |
      | t16  | Oar one | oars    | An oar of a boat   |
      | t17  | Oar two | paddles | A paddle of a boat |
    And the tags of "site" are counted and their vectors made, as the background does
    When the user relates to the tag "oars" of "site" its "paddles" as different
    Then among the tags alike its "oars" of "site", its "paddles" is different
    And the tags alike its "oars" of "site" but those told apart are one fewer, none told apart
    And the tags alike its "oars" of "site" read a row at a time are the same rows
    And the tags alike its "oars" of "site" searched by "freight cargo" are as many, the likest first
    When the user relates to the tag "oars" of "site" its "paddles" as none
    Then among the tags alike its "oars" of "site", its "paddles" is none

  Scenario: Under a tag: a work with the child has the parent by it; never under its own descendant; not taken away
    Given the extension sends the works of "site":
      | work | title    | tags        | annotation                         |
      | t18  | Deck one | decks       | A deck of a ship                   |
      | t19  | Deck two | stardecks   | A deck of a starship               |
      | t1   | Hull one | hulls,cargo | Ships carry cargo between stations |
    When the user relates to the tag "decks" of "site" its "stardecks" as child
    Then among the tags alike its "decks" of "site", its "stardecks" is child
    When the user answers on the works of "site":
      | work | field | value     | answer |
      | t19  | tags  | stardecks | yes    |
    Then the work "t19" of "site" has its tag "decks" by its "stardecks" or likely, not offered, shown before it
    # A tag of several parents
    When the user relates to the tag "cargo" of "site" its "stardecks" as child
    Then the tag "stardecks" of "site" is under its tag "decks"
    And the tag "stardecks" of "site" is under its tag "cargo"
    When the user relates to the tag "cargo" of "site" its "stardecks" as none
    # A tag never under its own descendant
    And the user relates to the tag "cargo" of "site" its "decks" as child
    Then putting the tag "cargo" of "site" under its tag "stardecks" is refused: it is above it
    When the user relates to the tag "cargo" of "site" its "decks" as none
    Then saying the work "t19" of "site" has not its tag "decks" is refused: a tag under it said
    # The answer on the child taken back, the parent taken away: the child goes with it, not shown, not offered
    When the user answers on the works of "site":
      | work | field | value     | answer     |
      | t19  | tags  | stardecks | taken back |
      | t19  | tags  | decks     | no         |
    Then the work "t19" of "site" shows none of its tags:
      | stardecks |
    And the work "t19" of "site" shows among its tags:
      | decks | crossed out |
    And the more tags of the work "t19" of "site" offer not the tag of its "stardecks"
    # The other way round: above it
    When the user relates to the tag "decks" of "site" its "stardecks" as parent
    Then the tag "decks" of "site" is under its tag "stardecks"
    When the user relates to the tag "decks" of "site" its "stardecks" as none

  Scenario: A tag the user makes up on a work by its name is a new tag of that name; the same name, the same tag
    Given the extension sends the works of "site":
      | work | title      | tags        | annotation                         |
      | t1   | Hull one   | hulls,cargo | Ships carry cargo between stations |
      | t3   | Hull three | hulls       | A hull breach in deep space        |
    When the user makes up on the work "t1" of "site" the tag "Пустота"
    And the user makes up on the work "t3" of "site" the tag "пустота" again

  Scenario: A tag whose every site's tag is of no work now is named as its site names it, never by its id
    Given the extension sends the works of "site":
      | work | title       | tags      | annotation                  |
      | t20  | Hull adrift | driftwood | A hull adrift in deep space |
    And the extension sends the works of "site":
      | work | title       | annotation                  |
      | t20  | Hull adrift | A hull adrift in deep space |
    When the tags are named and counted, as after the quiet
    Then the tag of the site's "driftwood" of "site" is shown named "Driftwood"

  Scenario: A tag whose site's tags moved to another is no tag of their site at once, the counts not made again
    Given the extension sends the works of "site":
      | work | title       | tags           | annotation                  |
      | t21  | Hull afloat | flotsam,jetsam | A hull afloat in deep space |
    And the tags are named and counted, as after the quiet
    When the user binds the site's tag "flotsam" of "site" to the tag of its "jetsam"
    Then the tags of the site "site" include the tag of its "jetsam", not the one its "flotsam" left

  Scenario: A tag that keeps its works out removes those kept and keeps out those of it written after, of every site
    Given the extension sends the works of "site":
      | work | title    | tags            | annotation        |
      | ko1  | Kept one | smugglers,ships | A smugglers' tale |
    Then the tag of the site's "smugglers" of "site" keeps 1 work out once it keeps them out
    When the background has run
    Then the site "site" keeps no work "ko1"
    # Written again by the site, not kept - nor anything of it written after its tags
    Given the extension sends the works of "site":
      | work | title    | tags      | annotation      |
      | ko2  | Kept two | smugglers | Smugglers again |
    Then the site "site" keeps no work "ko2"
    # A work without it is kept; taken back, its works are kept again
    Given the extension sends the works of "site":
      | work | title      | tags  | annotation  |
      | ko3  | Kept three | ships | Ships alone |
    Then the site "site" keeps the work "ko3"
    When the user lets the works of the tag of the site's "smugglers" of "site" in
    And the extension sends the works of "site":
      | work | title    | tags      | annotation      |
      | ko2  | Kept two | smugglers | Smugglers again |
    Then the site "site" keeps the work "ko2"
