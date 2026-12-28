@ci
Feature: The groups of the tags and the tags of a universe
  Every tag is of a group, one list of them for the whole application in the order a work's tags are shown, the
  spoilers among them; a tag is general or of universes, offered to the works of those universes alone - a crossover
  taking the tags of each of its universes - and a general tag is never under a tag of a universe (docs/tagging.md).
  A tag is of several universes, each said by hand or by a site: of the fandoms the site puts its tag in, bound to
  universes. Of a site of its own ("tagverse") of a kind of books of its own ("agentbooks"), its models of its own
  works; AO3's tags of its pages saved.

  Scenario: The groups listed in their order, a tag put in a group and made of a universe, the list filtered by them
    Then the groups of the tags are, in order:
      | key                  | spoiler |
      | direction            | no      |
      | genre                | no      |
      | tone                 | no      |
      | canon-relation       | no      |
      | narration            | no      |
      | form                 | no      |
      | place                | no      |
      | time                 | no      |
      | society              | no      |
      | characters           | no      |
      | relationships        | no      |
      | situations           | no      |
      | premises             | no      |
      | themes               | no      |
      | canon-events         | yes     |
      | character-deviations | no      |
      | universe-deviations  | no      |
      | harm                 | yes     |
      | ending               | yes     |
      | sex                  | no      |
      | game                 | no      |
      | service              | no      |
      | misc                 | no      |
    Given the extension sends the works of "tagverse":
      | work | title     | tags                | annotation           | fandoms     |
      | tv1  | Grove one | tvgrove,tvhearth    | A grove of old alder | alder:Alder |
      | tv2  | Hearth    | tvhearth,tvwildwood | A hearth of birch    | birch:Birch |
    When the background has run
    Then the screen of the tags lists by groups and universes of "tagverse":
      | group | universe | tag     | listed |
      | misc  |          | tvgrove | yes    |
      | place |          | tvgrove | no     |
    When the user sorts the tags of "tagverse":
      | tag        | group | universe                 |
      | tvgrove    | place | fandom alder of tagverse |
      | tvhearth   | time  |                          |
      | tvwildwood |       | fandom birch of tagverse |
      | tvwildwood |       | general                  |
    Then the screen of the tags lists by groups and universes of "tagverse":
      | group | universe                 | tag      | listed |
      | place |                          | tvgrove  | yes    |
      | misc  |                          | tvgrove  | no     |
      |       | fandom alder of tagverse | tvgrove  | yes    |
      |       | fandom birch of tagverse | tvgrove  | no     |
      | time  |                          | tvhearth | yes    |
    And the tags of "tagverse" are shown of their groups and universes on the work "tv1":
      | tag        | group | universe                 |
      | tvgrove    | place | fandom alder of tagverse |
      | tvhearth   | time  | general                  |
      | tvwildwood | misc  | general                  |
    When the user sorts the tags of "tagverse":
      | tag      | group   |
      | tvgrove  | society |
      | tvhearth | society |
    Then the screen of the tags lists by groups and universes of "tagverse":
      | group   | universe                 | tag      | listed |
      | society | fandom alder of tagverse | tvgrove  | yes    |
      | society |                          | tvhearth | yes    |
      | place   |                          | tvgrove  | no     |
    And the tags of "tagverse" are shown of their groups and universes on the work "tv1":
      | tag      | group   | universe                 |
      | tvgrove  | society | fandom alder of tagverse |
      | tvhearth | society | general                  |
    # A general tag is never under a tag of a universe, and a tag with one of another universe under it is made of none
    When the user says on the screens of the tags of "tagverse":
      | tag        | says     | what     | refused                 |
      | tvhearth   | is under | tvgrove  | tagGeneralUnderUniverse |
      | tvgrove    | is under | tvhearth |                         |
      | tvwildwood | is under | tvhearth |                         |
    Then making the tag "tvhearth" of "tagverse" of the universe "fandom birch of tagverse" is refused: tagUnderOtherUniverse

  Scenario: A tag made of a universe takes the general tags under it; one of another universe under it is refused
    Given the extension sends the works of "tagverse":
      | work | title        | tags                                          | annotation             | fandoms                   |
      | tw1  | Willow one   | twstrong,twmighty,twtitanic,twgentle,twsoftly | Under the willow       | twwillow:Twwillow         |
      | tw2  | Willow shoot | twsapling                                     | Under the young willow | twwillowling:Twwillowling |
      | tw3  | Rowan one    | twrowanish                                    | Under the rowan        | twrowan:Twrowan           |
    When the background has run
    And the user relates the universes:
      | universe                        | relation | other                       |
      | fandom twwillowling of tagverse | under    | fandom twwillow of tagverse |
    And the user sorts the tags of "tagverse":
      | tag        | universe                        |
      | twsapling  | fandom twwillowling of tagverse |
      | twrowanish | fandom twrowan of tagverse      |
    And the user says on the screens of the tags of "tagverse":
      | tag        | says     | what     |
      | twmighty   | is under | twstrong |
      | twtitanic  | is under | twmighty |
      | twsapling  | is under | twstrong |
      | twsoftly   | is under | twgentle |
      | twrowanish | is under | twgentle |
    # The general tags under it, however far, go with it; one of a universe under its universe stays as it is
    And the user makes the tag "twstrong" of "tagverse" of the universe "fandom twwillow of tagverse": 2 tags under it go with it
    Then the tags of "tagverse" are shown of their groups and universes on the work "tw1":
      | tag       | group | universe                        |
      | twstrong  | misc  | fandom twwillow of tagverse     |
      | twmighty  | misc  | fandom twwillow of tagverse     |
      | twtitanic | misc  | fandom twwillow of tagverse     |
      | twsapling | misc  | fandom twwillowling of tagverse |
    # One of another universe under it: refused as a whole, the general one under it left general
    And making the tag "twgentle" of "tagverse" of the universe "fandom twwillow of tagverse" is refused: tagUnderOtherUniverse
    And the tags of "tagverse" are shown of their groups and universes on the work "tw1":
      | tag        | group | universe                   |
      | twgentle   | misc  | general                    |
      | twsoftly   | misc  | general                    |
      | twrowanish | misc  | fandom twrowan of tagverse |

  Scenario: A tag of AO3 is of the universes of the fandoms the site puts it in, as the site says; bound by hand besides
    Given the extension sends the page "https://archiveofourown.org/works/94558111" saved as "source-ao3/pages/oneshot.html"
    And the extension sends the works of "tagverse":
      | work | title       | tags      | annotation          | fandoms             |
      | tw9  | Ishval told | twishvala | The war in the east | twishval:Twishval   |
    When the background has run
    And the user says on the screens of the tags of "ao3":
      | tag          | says     | what                                            |
      | first kill   | is under | ishbal \| ishval civil war (fullmetal alchemist) |
      | gun violence | is under | ishbal \| ishval civil war (fullmetal alchemist) |
      | betrayal     | is under | ishbal \| ishval civil war (fullmetal alchemist) |
    And the extension sends the page "https://archiveofourown.org/tags/Ishbal%20%7C%20Ishval%20Civil%20War%20(Fullmetal%20Alchemist)" saved as "source-ao3/pages/tag-fandoms.html"
    # Of the three fandoms the site puts it in, the two of the work read are bound to universes: those, said by AO3
    Then the tag "ishbal | ishval civil war (fullmetal alchemist)" of "ao3" is of the universes:
      | universe                                               | said |
      | fandom Fullmetal Alchemist - All Media Types of ao3    | ao3  |
      | fandom Fullmetal Alchemist: Brotherhood & Manga of ao3 | ao3  |
    And the screen of the tags lists by groups and universes of "ao3":
      | universe                                               | tag                                             | listed |
      | fandom Fullmetal Alchemist: Brotherhood & Manga of ao3 | ishbal \| ishval civil war (fullmetal alchemist) | yes    |
      | fandom twishval of tagverse                            | ishbal \| ishval civil war (fullmetal alchemist) | no     |
    # The site gave the parent its fandoms after these links were made. They can be taken back one at a time.
    When the user says on the screens of the tags of "ao3":
      | tag          | says              | what                                            |
      | first kill   | is unrelated to   | ishbal \| ishval civil war (fullmetal alchemist) |
      | gun violence | is different from | ishbal \| ishval civil war (fullmetal alchemist) |
      | betrayal     | is unrelated to   | ishbal \| ishval civil war (fullmetal alchemist) |
    Then the tag "first kill" of "ao3" shows:
      | above | none |
    And the tag "gun violence" of "ao3" shows:
      | above | none |
    And the tag "betrayal" of "ao3" shows:
      | above | none |
    # Bound by hand to one of them by the owner and to another universe by an agent: every word kept, with who said it
    When the user sorts the tags of "ao3":
      | tag                                             | universe                                            | said by          |
      | ishbal \| ishval civil war (fullmetal alchemist) | fandom Fullmetal Alchemist - All Media Types of ao3 |                  |
      | ishbal \| ishval civil war (fullmetal alchemist) | fandom twishval of tagverse                         | ai-notes/tagger |
    Then the tag "ishbal | ishval civil war (fullmetal alchemist)" of "ao3" is of the universes:
      | universe                                               | said                  |
      | fandom Fullmetal Alchemist - All Media Types of ao3    | ao3, by hand          |
      | fandom Fullmetal Alchemist: Brotherhood & Manga of ao3 | ao3                   |
      | fandom twishval of tagverse                            | agent ai-notes/tagger |
    # An agent takes back the links of agents alone: the owner's stays
    When the user sorts the tags of "ao3":
      | tag                                             | universe | said by          |
      | ishbal \| ishval civil war (fullmetal alchemist) | general  | ai-notes/tagger |
    Then the tag "ishbal | ishval civil war (fullmetal alchemist)" of "ao3" is of the universes:
      | universe                                               | said         |
      | fandom Fullmetal Alchemist - All Media Types of ao3    | ao3, by hand |
      | fandom Fullmetal Alchemist: Brotherhood & Manga of ao3 | ao3          |
    # The owner's word on an agent's link makes it the owner's
    When the user sorts the tags of "ao3":
      | tag                                             | universe                    | said by          |
      | ishbal \| ishval civil war (fullmetal alchemist) | fandom twishval of tagverse | ai-notes/tagger |
      | ishbal \| ishval civil war (fullmetal alchemist) | fandom twishval of tagverse |                  |
    Then the tag "ishbal | ishval civil war (fullmetal alchemist)" of "ao3" is of the universes:
      | universe                                               | said         |
      | fandom Fullmetal Alchemist - All Media Types of ao3    | ao3, by hand |
      | fandom Fullmetal Alchemist: Brotherhood & Manga of ao3 | ao3          |
      | fandom twishval of tagverse                            | by hand      |
    And the screen of the tags lists by groups and universes of "ao3":
      | universe                    | tag                                             | listed |
      | fandom twishval of tagverse | ishbal \| ishval civil war (fullmetal alchemist) | yes    |
    # Taken back by hand, one and then every one: the site's word stays
    When the user unbinds the tag "ishbal | ishval civil war (fullmetal alchemist)" of "ao3" from the universe "fandom twishval of tagverse"
    And the user sorts the tags of "ao3":
      | tag                                             | universe |
      | ishbal \| ishval civil war (fullmetal alchemist) | general  |
    Then the tag "ishbal | ishval civil war (fullmetal alchemist)" of "ao3" is of the universes:
      | universe                                               | said |
      | fandom Fullmetal Alchemist - All Media Types of ao3    | ao3  |
      | fandom Fullmetal Alchemist: Brotherhood & Manga of ao3 | ao3  |

  @ci
  Scenario: A tag of a universe is offered to the works of its universe and to a crossover, never to a work of another
    Given the extension sends the works of "tagverse":
      | work | title       | tags         | annotation                   | fandoms                         |
      | tu1  | Alder one   | tuoak,tuhome | Under the alder of the vale  | tualder:Tualder                 |
      | tu2  | Alder two   | tuoak,tuhome | Under the alder of the hill  | tualder:Tualder                 |
      | tu3  | Alder three | tuoak        | Under the alder of the brook | tualder:Tualder                 |
      | tu4  | Birch one   | tuhome       | Under the birch of the vale  | tubirch:Tubirch                 |
      | tu5  | Birch two   | tuhome       | Under the birch of the hill  | tubirch:Tubirch                 |
      | tus  | Stray       |              | Under the birch alone        | tubirch:Tubirch                 |
      | tux  | Cross       |              | Under the alder and birch    | tualder:Tualder,tubirch:Tubirch |
    # A tag is learnt of the user's answers on it
    And the user answers on the works of "tagverse":
      | work | field    | value   | answer    |
      | tu1  | tags     | tuoak   | yes       |
      | tu2  | tags     | tuoak   | yes       |
      | tu3  | tags     | tuoak   | yes       |
      | tu4  | tags     | tuoak   | no        |
      | tu1  | tags     | tuhome  | yes       |
      | tu2  | tags     | tuhome  | yes       |
      | tu4  | tags     | tuhome  | yes       |
      | tu5  | tags     | tuhome  | yes       |
      | tu3  | tags     | tuhome  | no        |
      | tus  | universe | Tubirch | yes       |
      | tus  | universe |         | all named |
      | tux  | universe | Tualder | yes       |
      | tux  | universe | Tubirch | yes       |
      | tux  | universe |         | all named |
    And the background has run
    And the background has run
    Then the work "tus" of "tagverse" is offered its tags:
      | tuoak | some |
    When the user sorts the tags of "tagverse":
      | tag   | universe                   |
      | tuoak | fandom tualder of tagverse |
    And the background has run
    Then the work "tus" of "tagverse" is offered its tags:
      | tuoak  | none |
      | tuhome | some |
    And the work "tux" of "tagverse" is offered its tags:
      | tuoak | some |
