@ci
Feature: The site's tags as the application's own
  A site's tags are bound to normalized tags the user merges, names, binds to the entries of a catalogue, ignores, puts
  above and under one another, as the catalogue offers or not; a tag the user makes up on a work; a tag that keeps its
  works out. Of the site "site", the books, its catalogue "fake": E1 a hull (Корпус), E2 a vessel (Судно), E3 a craft
  (Аппарат), E4 a sail (Парус), E6 a keel (Киль), E7 a dinghy (Шлюпка). Every scenario of tags of its own; whatever
  the user said on the screens of the tags taken back after it.

  Scenario: Every site's tag bound to a tag of its own name, a synonym the site names bound to the same tag
    # A synonym the site names of its tag before any work has it: kept, bound once the tag is
    Given the extension sends the page "https://site.example/synonyms/cargo": "Freight"
    Then the screen of the tags lists of "site":
      | filter               | tag     | listed       |
      | searched for freight | freight | no tag of it |
    Given the extension sends the works of "site":
      | work | title    | tags        | annotation                              |
      | t1   | Hull one | hulls,cargo | Ships carry cargo between stations      |
      | t2   | Hull two | starhulls   | Freighters carry cargo between stations |
    Then the tag "hulls" of "site" shows:
      | site's tags | site:hulls |
    And the tag "starhulls" of "site" shows:
      | site's tags | site:starhulls |
    And the tag "cargo" of "site" shows:
      | site's tags | site:cargo, site:freight |
    # One named of a tag bound already: at once
    When the extension sends the page "https://site.example/synonyms/cargo": "Freight, Shipment"
    Then the tag "cargo" of "site" shows:
      | site's tags | site:cargo, site:freight, site:shipment |
    When the background has run
    Then the tag "cargo" of "site" shows:
      | site's tag site:cargo    | Cargo, 1 work, 0 graded, 0 liked     |
      | site's tag site:freight  | Freight, 0 works, 0 graded, 0 liked  |
      | site's tag site:shipment | Shipment, 0 works, 0 graded, 0 liked |
    And the screen of the tags lists of "site":
      | filter                | tag   | listed |
      | searched for shipment | cargo | yes    |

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
    When the background has run
    # Offered alike, nothing merged by itself
    Then the tags alike the tag "hulls" of "site" show:
      | tag         | as    | searched |
      | starhulls   | none  | hull     |
      | site's tags | hulls | hull     |
    And the tag "hulls" of "site" shows:
      | site's tags | site:hulls |
    When the user opens the screen of the tag "starhulls" of "site"
    And the user says on the screens of the tags of "site":
      | tag       | says              | what   |
      | starhulls | is under          | cargo  |
      | starhulls | is different from | dories |
      | starhulls | is merged into    | hulls  |
    And the background has run
    # Each site's tag with its own works: the work with both counted in both, once in the tag; named by the name of the
    # liked work: t2, graded 5, has "Starhulls"; its names in the order the name is chosen by
    Then the tag "hulls" of "site" shows:
      | works                     | 4                                     |
      | site's tags               | site:hulls, site:starhulls            |
      | site's tag site:hulls     | Hulls, 3 works, 0 graded, 0 liked     |
      | site's tag site:starhulls | Starhulls, 2 works, 1 graded, 1 liked |
      | above                     | Cargo                                 |
      | name                      | Starhulls                             |
      | named by                  | the liked works                       |
      | names                     | Starhulls, Hulls                      |
    And the screen of the tag opened says there is no such tag
    And the tags alike the tag "hulls" of "site" show:
      | tag    | as        |
      | dories | different |
    And the user's words on the tags of the work "t3" of "site" are:
      | hulls | yes |
    When the user says on the screens of the tags of "site":
      | tag   | says     | what    |
      | hulls | is named | Корпуса |
    Then the tag "hulls" of "site" shows:
      | name     | Корпуса          |
      | named by | the user         |
      | names    | Starhulls, Hulls |
    And the work "t3" of "site" shows among its tags:
      | Корпуса |
    And the tags to add to a work of "site" are found so:
      | searched | tag   | found       | named   |
      | starhull | hulls | first, once | Корпуса |
    When the user says on the screens of the tags of "site":
      | tag   | says                  |
      | hulls | is named by its sites |
    Then the tag "hulls" of "site" shows:
      | named by | the liked works |

  Scenario: A tag bound to an entry of a catalogue: named by its label, found by any of its names, filtered by its source
    Given the extension sends the works of "site":
      | work | title       | tags    | annotation            |
      | t5   | Plating one | plating | The plating of a hull |
    Then the entries of the catalogues found by "hull" are:
      | E1 of fake | none |
    When the user says on the screens of the tags of "site":
      | tag     | says                  | what       |
      | plating | is bound to the entry | E1 of fake |
    Then the tag "plating" of "site" shows:
      | name        | Корпус                  |
      | named by    | its entry               |
      | entries     | E1                      |
      | names of E1 | Hull, Ship hull, Корпус |
    And the entries of the catalogues found by "E1" are:
      | E1 of fake | Корпус |
    And the screen of the tags lists of "site":
      | filter                 | tag     | listed |
      | searched for ship hull | plating | yes    |
      | of fake                | plating | alone  |
      | of site, not of fake   | plating | no     |
      | of site                | plating | yes    |
    And the screen of the tags filters by the sources "site, fake", among others

  Scenario: A tag ignored is kept with its work and read by the models, never offered to mark
    Given the extension sends the works of "site":
      | work | title         | tags    | annotation             |
      | t6   | Rigging one   | rigging | The ropes of a ship    |
      | t7   | Rigging two   | ropes   | More ropes of a ship   |
      | t22  | Rigging three | rigging | The shrouds of a ship  |
    And the user answers on the works of "site":
      | work | field | value   | answer |
      | t6   | tags  | rigging | yes    |
    # The model of the grades reads a tag of two graded works at least
    And the user grades the works "t6, t22" of "site" 5
    And the user grades the work "t7" of "site" 1
    And the background has run
    And the user has the model of the grades of "books" fitted
    Then the expectation of the work "t6" of "site" is explained by its tag "rigging": yes
    When the user says on the screens of the tags of "site":
      | tag     | says       |
      | rigging | is ignored |
    Then the screen of the tags lists of "site":
      | filter      | tag     | listed |
      | ignored     | rigging | alone  |
      | not ignored | rigging | no     |
    And the tag "rigging" of "site" shows:
      | ignored | yes |
    # The sites' own tags reach the inputs of every model, an ignored one too (owner, 2026-12-11): ignoring a tag only
    # keeps it from being offered to mark
    When the background has run
    And the user has the model of the grades of "books" fitted
    Then the expectation of the work "t6" of "site" is explained by its tag "rigging": yes
    And the work "t6" of "site" shows among its tags:
      | Rigging |
    And the more tags of the work "t7" of "site" offer none of:
      | rigging |
    And the more values of the field "no-such" of the work "t7" of "site" are refused: no such field
    And the tags to add to a work of "site" are found so:
      | searched | tag     | found |
      | rigging  | rigging | no    |
      | nothing  | rigging | no    |
    When the user says on the screens of the tags of "site":
      | tag     | says           |
      | rigging | is not ignored |
    Then the tags to add to a work of "site" are found so:
      | searched | tag     | found |
      | rigging  | rigging | yes   |
    And the expectation of the work "t6" of "site" is explained by its tag "rigging": yes
    And the user takes back the grades of the works "t6, t22, t7" of "site"

  Scenario: A second entry besides: the first still names the tag, every one describes it; unbound, the sites name it
    Given the extension sends the works of "site":
      | work | title       | tags    | annotation            |
      | t5   | Plating one | plating | The plating of a hull |
    And the extension sends the page "https://site.example/tags/plating": "The plating of ships"
    When the user says on the screens of the tags of "site":
      | tag     | says                  | what       |
      | plating | is bound to the entry | E1 of fake |
      | plating | is bound to the entry | E2 of fake |
    Then the tag "plating" of "site" shows:
      | entries      | E1, E2                                                       |
      | name         | Корпус                                                       |
      | descriptions | site: The plating of ships; fake: the body of a ship; fake: a ship |
    # The user's own name over the entry's
    When the user says on the screens of the tags of "site":
      | tag     | says     | what    |
      | plating | is named | Обшивка |
    Then the tag "plating" of "site" shows:
      | name     | Обшивка  |
      | named by | the user |
    When the user says on the screens of the tags of "site":
      | tag     | says                      | what       |
      | plating | is named by its sites     |            |
      | plating | is unbound from the entry | E1 of fake |
    Then the tag "plating" of "site" shows:
      | entries | E2    |
      | name    | Судно |
    When the user says on the screens of the tags of "site":
      | tag     | says                      | what       |
      | plating | is unbound from the entry | E2 of fake |
    Then the tag "plating" of "site" shows:
      | entries  | none          |
      | name     | Plating       |
      | named by | all its works |

  Scenario: A hull a kind of vessel in the catalogue: the vessel's tag offered above the hull's till said so
    Given the extension sends the works of "site":
      | work | title       | tags    | annotation            |
      | t5   | Plating one | plating | The plating of a hull |
      | t8   | Vessel one  | vessels | A vessel at sea       |
    When the user says on the screens of the tags of "site":
      | tag     | says                  | what       |
      | plating | is bound to the entry | E1 of fake |
      | vessels | is bound to the entry | E2 of fake |
    Then the tag "plating" of "site" shows:
      | offered by the catalogue | under Судно by Корпус, Судно |
    And the tag "vessels" of "site" shows:
      | offered by the catalogue | above Корпус by Корпус, Судно |
    # Read again from the catalogue: the same entries, the same offer
    When the user says on the screens of the tags of "site":
      | tag     | says                       |
      | plating | has its entries read again |
    Then the tag "plating" of "site" shows:
      | entries | E1 |
    And the tags' graph offers:
      | offer | tags               | path          |
      | link  | Корпус under Судно | Корпус, Судно |
    # Said: offered no more
    When the user says on the screens of the tags of "site":
      | tag     | says     | what    |
      | plating | is under | vessels |
    Then the tag "plating" of "site" shows:
      | offered by the catalogue | none |
    When the user says on the screens of the tags of "site":
      | tag     | says            | what    |
      | plating | is unrelated to | vessels |
    # Said through a tag between them: offered no more
    Given the extension sends the works of "site":
      | work | title    | tags  | annotation         |
      | t9   | Keel one | keels | The keel of a hull |
    When the user says on the screens of the tags of "site":
      | tag     | says     | what    |
      | plating | is under | keels   |
      | keels   | is under | vessels |
    Then the tag "plating" of "site" shows:
      | offered by the catalogue | none |
    And the tag "vessels" of "site" shows:
      | offered by the catalogue | none |
    When the user says on the screens of the tags of "site":
      | tag     | says            | what    |
      | keels   | is unrelated to | vessels |
      | plating | is unrelated to | keels   |
    # A tag of the craft, two kinds up from the hull: offered above the vessel's, never over its head above the hull's
    Given the extension sends the works of "site":
      | work | title     | tags   | annotation          |
      | t10  | Craft one | crafts | A craft of the void |
    When the user says on the screens of the tags of "site":
      | tag    | says                  | what       |
      | crafts | is bound to the entry | E3 of fake |
    Then the tags' graph offers:
      | offer | tags                |
      | link  | Корпус under Судно  |
      | link  | Судно under Аппарат |
    When the user says on the screens of the tags of "site":
      | tag    | says                      | what       |
      | crafts | is unbound from the entry | E3 of fake |
    # Bound while the catalogue is silent of what the entry is a kind of: read as the application starts again
    Given the extension sends the works of "site":
      | work | title      | tags     | annotation            |
      | t11  | Dinghy one | dinghies | A dinghy towed astern |
    When the user says on the screens of the tags of "site":
      | tag      | says                                         | what       |
      | dinghies | is bound, the catalogue silent, to the entry | E7 of fake |
    Then the tag "dinghies" of "site" shows:
      | offered by the catalogue | none |
    When the application starts again
    Then the tag "dinghies" of "site" shows:
      | offered by the catalogue | under Судно by Шлюпка, Судно |

  Scenario: A hull and a sail kinds of craft: a new tag of it offered above both and made, or a tag of its name bound
    Given the extension sends the works of "site":
      | work | title       | tags    | annotation            |
      | t5   | Plating one | plating | The plating of a hull |
      | t12  | Sail one    | sails   | A sail in the wind    |
    When the user says on the screens of the tags of "site":
      | tag     | says                  | what       |
      | plating | is bound to the entry | E1 of fake |
      | sails   | is bound to the entry | E4 of fake |
    Then the tags' graph offers:
      | offer     | tags                | entry | tag there |
      | tag above | above Корпус, Парус | E3    | none      |
    # Said too general: still listed, as rejected - the screen hides it unless asked - and taken back
    When the user says the entry "E3" of "fake" is too general
    Then the tags' graph offers:
      | offer                  | tags                | entry |
      | tag above, too general | above Корпус, Парус | E3    |
    When the user says the entry "E3" of "fake" is not too general
    Then the tags' graph offers:
      | offer     | tags                | entry |
      | tag above | above Корпус, Парус | E3    |
    When the user takes the offer of the tags' graph
    Then the tag made shows:
      | name    | Аппарат       |
      | under   | Корпус, Парус |
      | entries | E3            |
    And the tags' graph offers nothing
    # A tag of the entry's name there already, bound to it not: that tag offered above both, not a new one
    When the user says on the screens of the tags of "site":
      | tag          | says                      | what         |
      | the tag made | is unrelated to           | plating      |
      | the tag made | is unrelated to           | sails        |
      | the tag made | is unbound from the entry | E3 of fake   |
      | the tag made | is named                  | Аппарат      |
    Then the tags' graph offers:
      | offer     | tags                | entry | tag there |
      | tag above | above Корпус, Парус | E3    | Аппарат   |
    When the user takes the offer of the tags' graph
    Then the tag made shows:
      | name    | Аппарат       |
      | under   | Корпус, Парус |
      | entries | E3            |
    # The hull put under the sail too: right under the craft over the sail's head - offered to be taken away
    When the user says on the screens of the tags of "site":
      | tag     | says     | what  |
      | plating | is under | sails |
    Then the tags' graph offers:
      | offer  | tags                                         |
      | unlink | Корпус under Аппарат over the head of Парус |

  Scenario: An entry said too general offers nothing above it; nothing offered above what a tag above holds already
    Given the extension sends the works of "site":
      | work | title       | tags    | annotation            |
      | t5   | Plating one | plating | The plating of a hull |
      | t12  | Sail one    | sails   | A sail in the wind    |
      | t9   | Keel one    | keels   | The keel of a hull    |
    When the user says on the screens of the tags of "site":
      | tag     | says                  | what       |
      | plating | is bound to the entry | E1 of fake |
      | sails   | is bound to the entry | E4 of fake |
    Then the tags' graph offers:
      | offer     | tags                | entry |
      | tag above | above Корпус, Парус | E3    |
    # A vessel said too general: the craft, more general still, offered above the hull and the sail no more
    When the user says the entry "E2" of "fake" is too general
    Then the tags' graph offers nothing
    When the user says the entry "E2" of "fake" is not too general
    Then the tags' graph offers:
      | offer     | tags                | entry |
      | tag above | above Корпус, Парус | E3    |
    # A hull and a keel meet at the vessel: offered above them
    When the user says on the screens of the tags of "site":
      | tag   | says                      | what       |
      | sails | is unbound from the entry | E4 of fake |
      | sails | is bound to the entry     | E6 of fake |
    Then the tags' graph offers:
      | offer     | tags               | entry |
      | tag above | above Киль, Корпус | E2    |
    # The keels' tag of a keel too: the three meet at the vessel, offered above them all, once
    When the user says on the screens of the tags of "site":
      | tag   | says                  | what       |
      | keels | is bound to the entry | E6 of fake |
    Then the tags' graph offers:
      | offer     | tags                     | entry |
      | tag above | above Киль, Киль, Корпус | E2    |
      | merge     | Киль into Киль           | E6    |
    # Not once the craft, above the vessel, is above the two already: the vessel would say nothing the craft does not
    When the user says on the screens of the tags of "site":
      | tag            | says                                 | what       |
      | keels          | is unbound from the entry            | E6 of fake |
      | plating, sails | are put under a new tag of the entry | E3 of fake |
    Then the tags' graph offers nothing

  Scenario: A site's tag taken out of a merged tag to a new tag of its own, the answer staying with the tag
    Given the extension sends the works of "site":
      | work | title      | tags            | annotation           |
      | t13  | Mast one   | masts           | A mast of a ship     |
      | t14  | Mast two   | starmasts       | A mast of a starship |
      | t15  | Mast three | masts,starmasts | Two masts of a ship  |
    And the user answers on the works of "site":
      | work | field | value | answer |
      | t13  | tags  | masts | yes    |
    When the user says on the screens of the tags of "site":
      | tag       | says           | what  |
      | starmasts | is merged into | masts |
    And the background has run
    Then the tags alike the tag "masts" of "site" show:
      | tag              | as               |
      | site's tags      | masts, starmasts |
      | site's masts     | merged           |
      | site's starmasts | merged           |
    When the user says on the screens of the tags of "site":
      | tag       | says                             |
      | starmasts | is taken out to a tag of its own |
    And the background has run
    Then the tag "starmasts" of "site" shows:
      | works  | 2 |
      | graded | 0 |
      | liked  | 0 |
    And the tag "masts" of "site" shows:
      | site's tags | site:masts |
    And the user's words on the tags of the work "t13" of "site" are:
      | masts | yes |
    And the tags alike the tag "masts" of "site" show:
      | tag       | as   |
      | starmasts | none |

  Scenario: A tag told apart stays among the alike, marked; the rows of a relation hidden, a page at a time, searched for
    Given the extension sends the works of "site":
      | work | title   | tags    | annotation         |
      | t16  | Oar one | oars    | An oar of a boat   |
      | t17  | Oar two | paddles | A paddle of a boat |
    And the background has run
    When the user says on the screens of the tags of "site":
      | tag  | says              | what    |
      | oars | is different from | paddles |
    Then the tags alike the tag "oars" of "site" show:
      | tag     | as         | hidden    |
      | paddles | different  |           |
      | paddles | not listed | different |
    And the tags alike the tag "oars" of "site" are the same a row at a time, told apart hidden, searched for "freight cargo"
    When the user says on the screens of the tags of "site":
      | tag  | says            | what    |
      | oars | is unrelated to | paddles |
    Then the tags alike the tag "oars" of "site" show:
      | tag     | as   |
      | paddles | none |

  Scenario: Under a tag: a work with the child has the parent by it; never under its own descendant; not taken away
    Given the extension sends the works of "site":
      | work | title    | tags        | annotation                         |
      | t18  | Deck one | decks       | A deck of a ship                   |
      | t19  | Deck two | stardecks   | A deck of a starship               |
      | t1   | Hull one | hulls,cargo | Ships carry cargo between stations |
    When the user says on the screens of the tags of "site":
      | tag   | says     | what      |
      | decks | is above | stardecks |
    Then the tags alike the tag "decks" of "site" show:
      | tag       | as    |
      | stardecks | child |
    When the user answers on the works of "site":
      | work | field | value     | answer |
      | t19  | tags  | stardecks | yes    |
    Then the work "t19" of "site" shows among its tags:
      | Decks     | ↑ by an answer  |
      | Stardecks | confirmed, site |
    And the user's words on the tags of the work "t19" of "site" are:
      | stardecks | yes |
    # A tag of several parents
    When the user says on the screens of the tags of "site":
      | tag   | says     | what      |
      | cargo | is above | stardecks |
    Then the tag "stardecks" of "site" shows:
      | above | Cargo, Decks |
    # A tag never under its own descendant
    When the user says on the screens of the tags of "site":
      | tag       | says            | what      | refused  |
      | cargo     | is unrelated to | stardecks |          |
      | cargo     | is above        | decks     |          |
      | stardecks | is above        | cargo     | tagAbove |
      | cargo     | is unrelated to | decks     |          |
    Then the user's answers on the tags of the works of "site" are refused:
      | work | tag   | answer | refused    |
      | t19  | decks | no     | tagImplied |
    # The answer on the child taken back, the parent taken away: the child goes with it, not shown, not offered
    When the user answers on the works of "site":
      | work | field | value     | answer     |
      | t19  | tags  | stardecks | taken back |
      | t19  | tags  | decks     | no         |
    Then the work "t19" of "site" shows none of its tags:
      | stardecks |
    And the work "t19" of "site" shows among its tags:
      | decks | crossed out |
    And the more tags of the work "t19" of "site" offer none of:
      | stardecks |
    # The other way round: above it
    When the user says on the screens of the tags of "site":
      | tag   | says     | what      |
      | decks | is under | stardecks |
    Then the tag "decks" of "site" shows:
      | above | Stardecks |

  Scenario: A tag the user makes up on a work by its name is a new tag of that name; the same name, the same tag
    Given the extension sends the works of "site":
      | work | title      | tags        | annotation                         |
      | t1   | Hull one   | hulls,cargo | Ships carry cargo between stations |
      | t3   | Hull three | hulls       | A hull breach in deep space        |
    When the user answers on the works of "site":
      | work | field | value   | answer |
      | t1   | tags  | Пустота | yes    |
    Then the work "t1" of "site" shows among its tags:
      | Пустота | added |
    When the user adds to the work "t3" of "site" the tag named "пустота", a tag of that name, none made
    Then the work "t3" of "site" shows among its tags:
      | Пустота | added |

  Scenario: A tag whose every site's tag is of no work now is named as its site names it, never by its id
    Given the extension sends the works of "site":
      | work | title       | tags      | annotation                  |
      | t20  | Hull adrift | driftwood | A hull adrift in deep space |
    And the extension sends the works of "site":
      | work | title       | annotation                  |
      | t20  | Hull adrift | A hull adrift in deep space |
    When the background has run
    Then the tag "driftwood" of "site" shows:
      | name  | Driftwood |
      | works | 0         |

  Scenario: A tag whose site's tags moved to another is no tag of their site at once, the counts not made again
    Given the extension sends the works of "site":
      | work | title       | tags           | annotation                  |
      | t21  | Hull afloat | flotsam,jetsam | A hull afloat in deep space |
    And the background has run
    When the user says on the screens of the tags of "site":
      | tag     | says                 | what   |
      | flotsam | is bound to the tag of | jetsam |
    Then the screen of the tags lists of "site":
      | filter  | tag                  | listed |
      | of site | jetsam               | yes    |
      | of site | the tag flotsam left | no     |

  Scenario: A tag that keeps its works out removes those kept and keeps out those of it written after, of every site
    Given the extension sends the works of "site":
      | work | title    | tags            | annotation        |
      | ko1  | Kept one | smugglers,ships | A smugglers' tale |
    Then the tag "smugglers" of "site" shows:
      | works it would keep out | 1  |
      | keeps its works out     | no |
    When the user says on the screens of the tags of "site":
      | tag       | says                |
      | smugglers | keeps its works out |
    Then the tag "smugglers" of "site" shows:
      | keeps its works out | yes |
    When the background has run
    Then the site "site" keeps no work "ko1"
    # Written again by the site, not kept - nor anything of it written after its tags
    Given the extension sends the works of "site":
      | work | title    | tags      | annotation      |
      | ko2  | Kept two | smugglers | Smugglers again |
    # Its removal asked as it was written, done by the work of the queue
    And the background has run
    Then the site "site" keeps no work "ko2"
    # A work without it is kept; taken back, its works are kept again
    Given the extension sends the works of "site":
      | work | title      | tags  | annotation  |
      | ko3  | Kept three | ships | Ships alone |
    Then the site "site" keeps the work "ko3"
    When the user says on the screens of the tags of "site":
      | tag       | says              |
      | smugglers | lets its works in |
    And the extension sends the works of "site":
      | work | title    | tags      | annotation      |
      | ko2  | Kept two | smugglers | Smugglers again |
    Then the site "site" keeps the work "ko2"
