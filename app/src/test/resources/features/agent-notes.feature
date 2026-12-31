@ci @ai-notes
Feature: The notes and the decisions of the AI agents
  What the AI readers say a work has - of its tags, its main and secondary characters, its pairings -, the values a
  matcher finds saying it answered on the work as the user's are, the digests of the portions of its items, what the
  agents know of a universe's canon, every decision they make by the rules of the dictionary: the plugin "ai-notes", of
  a database of its own, the dictionaries keeping the results alone, moved as the works, the tags and the universes they
  name are merged, asked by its own API and shown in a tab of the screen of a work (docs/tagging.md). Of a site of its
  own ("notesite") of a kind of books of its own ("agentbooks").

  Scenario: The plugin listed with its tab of the screen of a work and its words
    Then the application lists the plugins:
      | plugin   | tabs            |
      | ai-notes | notes: Tab.notes |
    And the words of the namespaces are:
      | namespace | language | words                 |
      | ai-notes  | en       | Tab.notes: AI notes   |
      | ai-notes  | ru       | Tab.notes: Заметки ИИ |
      | ai-notes  | sr       | Tab.notes: Beleške VI |

  @mcp-cast
  Scenario: The MCP matcher sees where a namesake can be used and when the user changes that choice
    Given the user adds the universe "U2" of "fake"
    And the user adds the universe "U3" of "fake"
    Then the MCP matcher looking up "characters" of "notesite" finds:
      | name    | universes             | ignored |
      | Pilot   | U2 of fake,U3 of fake | no      |
      | Station |                       | yes     |
    When the user answers on the entry "U2" of "fake":
      | class | character | answer |
      |       | S1        | keep   |
    Then the MCP matcher looking up "secondary-characters" of "notesite" finds:
      | name    | universes  | ignored |
      | Station | U2 of fake | no      |
      | Diver   | U3 of fake | no      |
    When the user answers on the entry "U2" of "fake":
      | class | character | answer     |
      |       | S1        | taken back |
    Then the MCP matcher looking up "secondary-characters" of "notesite" finds:
      | name    | universes | ignored |
      | Station |           | yes     |

  Scenario: The MCP matcher sees the first tags for each spelling, with a tag matching several names once
    Given the extension sends the works of "notesite":
      | work | title | tags                            | annotation |
      | mq1  | Ships | mqbarge,mqboat,mqship,mqvessel | A fleet.   |
    And the user says on the screens of the tags of "notesite":
      | tag      | says           | what          |
      | mqbarge  | is merged into | mqboat        |
      | mqboat   | is named       | MQ boat       |
      | mqboat   | is under       | mqvessel      |
      | mqship   | is named       | MQ ship       |
      | mqvessel | is named       | MQ vessel     |
    Then the MCP matcher finds at most 2 tags per spelling on "notesite":
      | spelling | names           |
      | mQ       | MQ boat,MQ ship |
      | MQBARge  | MQ boat         |
      | q ves    | MQ vessel       |
      | mq_boat  |                 |
      | mq%ship  |                 |

  Scenario: An MCP client reads a chapter and submits checked evidence and matches, even after a lost response
    Given the extension sends the works of "notesite":
      | work  | title       | tags           | annotation      |
      | amcp  | The harbour | mcpsky,mcpboat | A boat arrives. |
      | amcp2 | At sea      | mcpvessel      | A boat departs. |
    And the user says on the screens of the tags of "notesite":
      | tag     | says     | what      |
      | mcpboat | is under | mcpvessel |
    And the extension sends the page "https://notesite.example/series/voyage": "Voyage|A trip.|amcp,amcp2"
    And the work "amcp" of "notesite" has the chapters:
      """
      Mcpsky and Mcpboat.
      """
    And the user answers on the works of "notesite":
      | work | field | value  | answer |
      | amcp | tags  | mcpsky | no     |
    And the user answers on the works "amcp" of "notesite":
      | field      | value | answer    |
      | characters |       | all named |
    When a local MCP reader opens the work "amcp" of "notesite"
    Then the MCP reader sees the series in the order given by "notesite":
      | work  | title       |
      | amcp  | The harbour |
      | amcp2 | At sea      |
    And the MCP reader reads the first chapter as "Mcpsky and Mcpboat." and a false quotation saves nothing
    And the MCP client sees "Mcpvessel" implied by site
    When the MCP reader submits "Mcpsky" and "Mcpboat" and the matcher answers their tags twice
    Then the MCP client sees "Mcpvessel" implied by answer
    Then the MCP client can page through tag answers and statements or verify them in one request each
    And the MCP reader marks all pairings named after reading the entire work
    Then the answers on the work "amcp" of "notesite" are said by:
      | field | value   | by                        | answer |
      | tags  | mcpsky  | the user                  | no     |
      | tags  | mcpboat | ai-notes/matcher-of-tests | yes    |
    And the fields of the work "amcp" of "notesite" named whole are said by:
      | field      | by                        |
      | pairings   | ai-notes/matcher-of-tests |
      | characters | the user                  |
    And the decisions of the work "amcp" of "notesite" are:
      | kind             | why     | undone | reviewed |
      | fieldComplete    |         | no     |          |
      | statementMatched | Mcpboat | no     |          |
      | statementMatched | Mcpsky  | no     |          |

  Scenario: An MCP matcher answers the universe kind once and leaves the owner's kind in place
    Given the extension sends the works of "notesite":
      | work  | title          | tags    | annotation              |
      | kmcp1 | The first trip | kindsea | In a borrowed universe. |
      | kmcp2 | The return     | kindsea | Another trip.           |
    And the work "kmcp1" of "notesite" has the chapters:
      """
      Back to the old kingdom.
      """
    And the work "kmcp2" of "notesite" has the chapters:
      """
      Return of the prince.
      """
    And the user answers on the works of "notesite":
      | work  | field | value      | answer |
      | kmcp2 | kind  | original   | yes    |
    When a local MCP reader opens the work "kmcp1" of "notesite"
    Then the MCP matcher cannot complete the empty list of universes
    When the MCP matcher identifies fan fiction from "Back to the old kingdom." and the selected kind is "fanfiction"
    Then the MCP matcher cannot complete the empty list of universes
    And the answers on the work "kmcp1" of "notesite" are said by:
      | field | value      | by                        | answer |
      | kind  | fanfiction | ai-notes/matcher-of-tests | yes    |
    When a local MCP reader opens the work "kmcp2" of "notesite"
    And the MCP matcher identifies fan fiction from "Return of the prince." and the selected kind is "original"
    Then the MCP matcher can complete the empty list of universes
    And the answers on the work "kmcp2" of "notesite" are said by:
      | field | value      | by       | answer |
      | kind  | original   | the user | yes    |

  Scenario: MCP digests follow the chapters of each edition and survive retries
    Given the extension sends the works of "notesite":
      | work | title      | annotation  |
      | dm1  | Out to sea | The voyage  |
      | dm2  | Voyage     | A new draft |
    And the work "dm1" of "notesite" has the chapters:
      """
      We cast off.

      We cross the bay.

      We arrive.
      """
    And the work "dm2" of "notesite" has the chapters:
      """
      We cast off.

      We cross the bay.
      """
    When the user says the work "dm1" of "notesite" and the work "dm2" of "notesite" of "agentbooks" are one work
    And a local MCP reader opens the work "dm1" of "notesite"
    Then the MCP reader opening "dm2" of "notesite" reads the text of "dm1" and sees the editions:
      | work | title      | synopsis    | chapters |
      | dm2  | Voyage     | A new draft | 2        |
      | dm1  | Out to sea | The voyage  | 3        |
    Then an unknown chapter or a reversed range leaves the MCP digests empty
    When the MCP reader submits these digests twice:
      | first | last | text             |
      | p2    | p2   | Arrival          |
      | p0    | p1   | Crossing the bay |
      | p2    | p2   | Arrival          |
    And the MCP reader submits these digests twice for "dm2":
      | first | last | text             |
      | p0    | p1   | Crossing the bay |
    Then the MCP reader sees these digests in chapter order:
      | work | first | last | text             |
      | dm1  | p0    | p1   | Crossing the bay |
      | dm1  | p2    | p2   | Arrival          |
      | dm2  | p0    | p1   | Crossing the bay |

  Scenario: Resume from the works with evidence, including summaries alone and merged editions
    Given the extension sends the works of "notesite":
      | work | title       | annotation      |
      | nw1  | Shoal       | Fishing at dawn |
      | nw2  | Shoal again | A new edition   |
      | nw3  | Estuary     | High tide       |
      | nw4  | Open seas   | Another trip    |
    And the work "nw1" of "notesite" has the chapters:
      """
      We reached the beach at sunrise.
      """
    When a reader says of the work "nw1" of "notesite":
      | field | group | role | text          | quote | part |
      | tags  | place |      | At the beach  |       |      |
      | tags  | time  |      | At sunrise    |       |      |
    And a reader digests the work "nw2" of "notesite":
      | first | last | text       |
      | p0    | p0   | The catch  |
    And a reader digests the work "nw3" of "notesite":
      | first | last | text       |
      | p0    | p0   | High water |
    And a local MCP reader opens the work "nw1" of "notesite"
    Then the MCP client finds the following notes for "nw1,nw2,nw3,nw4" of "notesite" across pages:
      | editions | statements | digests |
      | nw1      | 2          | 0       |
      | nw2      | 0          | 1       |
      | nw3      | 0          | 1       |
    When the user says the work "nw1" of "notesite" and the work "nw2" of "notesite" of "agentbooks" are one work
    Then the MCP client finds the following notes for "nw1,nw2,nw3,nw4" of "notesite" across pages:
      | editions | statements | digests |
      | nw1,nw2  | 2          | 1       |
      | nw3      | 0          | 1       |

  Scenario: A chapter can span several portions with distinct digests
    Given the extension sends the works of "notesite":
      | work | title     | annotation     |
      | dm3  | The storm | A long chapter |
    And the work "dm3" of "notesite" has the chapters:
      """
      The storm breaks at night.
      """
    When a local MCP reader opens the work "dm3" of "notesite"
    Then the MCP reader pages through 11 different summaries of the first chapter

  Scenario: A completion with no statements follows the work and is logged once per mark
    Given the extension sends the works of "notesite":
      | work | title     | annotation            |
      | fc1  | The pier  | A gull over the pier. |
      | fc2  | The jetty | A gull on the jetty.  |
    Then the agent cannot log completion of "pairings" on "fc1" of "notesite"
    When the user answers on the works "fc1" of "notesite":
      | field      | value | answer    |
      | characters |       | all named |
    Then the agent cannot log completion of "characters" on "fc1" of "notesite"
    When an agent says of the work "fc1" of "notesite" that its "pairings" are "all named"
    And the agent logs completion of "pairings" on "fc1" of "notesite" twice for "No couples"
    Then the decisions of the work "fc2" of "notesite" are:
      | kind | why | undone | reviewed |
    When the user says the work "fc2" of "notesite" and the work "fc1" of "notesite" of "agentbooks" are one work
    Then the decisions of the work "fc2" of "notesite" are:
      | kind          | why        | undone | reviewed |
      | fieldComplete | No couples | no     |          |
    When the user says of the pairs of works of "agentbooks":
      | first           | second          | word      |
      | fc2 of notesite | fc1 of notesite | DIFFERENT |
    Then the decisions of the work "fc1" of "notesite" are:
      | kind          | why        | undone | reviewed |
      | fieldComplete | No couples | no     |          |
    And the decisions of the work "fc2" of "notesite" are:
      | kind          | why        | undone | reviewed |
      | fieldComplete | No couples | no     |          |
    When the decision "No couples" is undone
    And an agent says of the work "fc1" of "notesite" that its "pairings" are "not all named"
    And an agent says of the work "fc1" of "notesite" that its "pairings" are "all named"
    And the agent logs completion of "pairings" on "fc1" of "notesite" twice for "Checked again"
    Then the decisions of the work "fc1" of "notesite" are:
      | kind          | why           | undone | reviewed |
      | fieldComplete | Checked again | no     |          |
      | fieldComplete | No couples    | yes    |          |
    When the user says the work "fc1" of "notesite" and the work "fc2" of "notesite" of "agentbooks" are one work
    Then the decisions of the work "fc2" of "notesite" are:
      | kind          | why           | undone | reviewed |
      | fieldComplete | Checked again | no     |          |
      | fieldComplete | No couples    | yes    |          |

  Scenario: Statements written, read, matched and answered on the work, kept as its works are merged and split
    Given the user adds the universe "U2" of "fake"
    And the extension sends the works of "notesite":
      | work | title         | tags            | annotation                                |
      | an1  | The wing      | anspace,anstorm | The Pilot flies. The Captain waits below. |
      | an2  | The wing, too | anspace         | The Pilot flies again. The Captain waits. |
    And the user answers on the works "an1" of "notesite":
      | field    | value      | answer |
      | universe | U2 of fake | yes    |
    # Written, they are answered in the order they were sent, whatever the order they are listed in
    When a reader says of the work "an1" of "notesite":
      | field                | group | role   | text                       | quote             | part |
      | characters           |       | central | The Pilot flies the wing  | The Pilot flies.  | p0   |
      | pairings             |       |        | The Pilot and the Captain are together |   |      |
      | tags                 | place |        | It happens in open space   | The Pilot flies.  | p0   |
      | tags                 | harm  |        | Someone is lost in a storm |                   |      |
      | secondary-characters |       | active | The Captain waits below    | The Captain waits | p0   |
    And the matcher finds the statement "It happens in open space" of the work "an1" of "notesite" said by:
      | anspace |
    And the matcher finds the statement "Someone is lost in a storm" of the work "an1" of "notesite" said by:
      | proposed | Lost in a storm |
    And the matcher finds the statement "The Captain waits below" of the work "an1" of "notesite" said by:
      | fake:C2 |
    And the matcher finds the statement "The Pilot flies the wing" of the work "an1" of "notesite" said by:
      | fake:C1 |
    And the matcher finds the statement "The Pilot and the Captain are together" of the work "an1" of "notesite" said by:
      | pair:fake:C1\|fake:C2 |
    Then the statements of the work "an1" of "notesite" are:
      | field                | group | role   | text                       | item                | values  | proposed        |
      | characters           |       | central | The Pilot flies the wing | an1 of notesite | Pilot | |
      | pairings             |       |        | The Pilot and the Captain are together | | Pilot / Captain | |
      | secondary-characters |       | active | The Captain waits below    | an1 of notesite | Captain |                 |
      | tags                 | place |        | It happens in open space   | an1 of notesite | Anspace |                 |
      | tags                 | harm  |        | Someone is lost in a storm |                     |         | Lost in a storm |
    And the work "an1" of "notesite" has of its secondary-characters:
      | what  | values  |
      | shown | fake:C2 |
    And the work "an1" of "notesite" has of its characters:
      | what  | values  |
      | shown | fake:C1 |
    And the work "an1" of "notesite" has of its pairings:
      | what  | values          |
      | given | Pilot / Captain |
    And the user's words on the tags of the work "an1" of "notesite" are:
      | anspace | yes |
    # A decision of the matcher of its statements, shown in the work's tab of the notes
    When the agents decide of the statements "It happens in open space" of the work "an1" of "notesite": "Open space is a place"
    Then the decisions of the work "an1" of "notesite" are:
      | kind             | why                   | undone | verdict |
      | statementMatched | Open space is a place | no     |         |
    # Two works one: the statements of both are of the one kept; told apart, those quoting the item taken out go with it
    When the user says the work "an1" of "notesite" and the work "an2" of "notesite" of "agentbooks" are one work
    Then the statements of the work "an2" of "notesite" are:
      | text                       | item                |
      | The Pilot flies the wing | an1 of notesite |
      | The Pilot and the Captain are together | |
      | The Captain waits below    | an1 of notesite |
      | It happens in open space   | an1 of notesite |
      | Someone is lost in a storm |                     |
    When the user says of the pairs of works of "agentbooks":
      | first               | second              | word      |
      | an2 of notesite | an1 of notesite | DIFFERENT |
    Then the statements of the work "an2" of "notesite" are:
      | text                       |
      | The Pilot and the Captain are together |
      | Someone is lost in a storm |
    And the statements of the work "an1" of "notesite" are:
      | text                     |
      | The Pilot flies the wing |
      | The Captain waits below  |
      | It happens in open space |
    # Two tags merged: the statement found said by the one merged is said by the one kept
    When the user says on the screens of the tags of "notesite":
      | tag     | says           | what    |
      | anspace | is merged into | anstorm |
    Then the statements of the work "an1" of "notesite" are:
      | text                     | values  |
      | The Pilot flies the wing | Pilot |
      | The Captain waits below  | Captain |
      | It happens in open space | Anstorm |
    When the statement "The Captain waits below" of the work "an1" of "notesite" is deleted
    Then the statements of the work "an1" of "notesite" are:
      | text                     |
      | The Pilot flies the wing |
      | It happens in open space |

  Scenario: One journal entry follows both statements, even after a split and an undo
    Given the extension sends the works of "notesite":
      | work  | title       | annotation  |
      | link1 | The crossing | The bridge. |
      | link2 | Another copy | The ferry.  |
    When a reader says of the work "link1" of "notesite":
      | field | group | text          | quote       | part |
      | tags  | place | The bridge    | The bridge. | p0   |
      | tags  | place | The two banks |             |      |
    And the agents decide of the statements "The bridge, The two banks" of the work "link1" of "notesite": "River bank"
    And the decision "River bank" is undone
    Then the decisions of the work "link1" of "notesite" are:
      | kind             | why        | undone | reviewed |
      | statementMatched | River bank | yes    |          |
    When the user says the work "link1" of "notesite" and the work "link2" of "notesite" of "agentbooks" are one work
    And the user says of the pairs of works of "agentbooks":
      | first             | second            | word      |
      | link2 of notesite | link1 of notesite | DIFFERENT |
    Then the decisions of the work "link2" of "notesite" are:
      | kind             | why        | undone | reviewed |
      | statementMatched | River bank | yes    |          |
    When the statement "The two banks" of the work "link2" of "notesite" is deleted
    Then the decisions of the work "link2" of "notesite" are:
      | kind | why | undone | reviewed |
    And the decisions of the work "link1" of "notesite" are:
      | kind             | why        | undone | reviewed |
      | statementMatched | River bank | yes    |          |

  Scenario: Digests written, read, kept as the works are merged, deleted
    Given the extension sends the works of "notesite":
      | work | title     | tags    | annotation        |
      | ad1  | The march | adtrail | A march begins    |
      | ad2  | The march | adtrail | The march goes on |
    When a reader digests the work "ad1" of "notesite":
      | first | last | text                          |
      | p0    | p2   | The march begins at the river |
      | p3    | p3   | The river is crossed by night |
    And a reader digests the work "ad2" of "notesite":
      | first | last | text                    |
      | p0    | p0   | The march goes on alone |
    When the user says the work "ad1" of "notesite" and the work "ad2" of "notesite" of "agentbooks" are one work
    Then the digests of the work "ad2" of "notesite" are:
      | item                | first | last | text                          |
      | ad1 of notesite | p0    | p2   | The march begins at the river |
      | ad1 of notesite | p3    | p3   | The river is crossed by night |
      | ad2 of notesite | p0    | p0   | The march goes on alone       |
    When the digest "The river is crossed by night" of the work "ad1" of "notesite" is deleted
    Then the digests of the work "ad1" of "notesite" are:
      | item                | first | last | text                          |
      | ad1 of notesite | p0    | p2   | The march begins at the river |
      | ad2 of notesite | p0    | p0   | The march goes on alone       |

  Scenario: A universe's facts written, read, made a tag, kept as the universe is merged into another, deleted
    Given the extension sends the works of "notesite":
      | work | title      | tags     | annotation          | fandoms     |
      | af1  | The siege  | afsiege  | The walls fall      | afelm:Afelm |
      | af2  | The relief | afrelief | The walls are saved | afoak:Afoak |
    And the background has run
    When an agent knows of the universe "fandom afelm of notesite":
      | group        | name               | ordinal | when         |
      | canon-events | The siege of walls | 2       | the 2nd year |
      | place        | The walls          |         |              |
      | canon-events | The founding       | 1       | the 1st year |
    And the fact "The siege of walls" of the universe "fandom afelm of notesite" is made the tag "afsiege" of "notesite"
    Then the facts of the universe "fandom afelm of notesite" are:
      | group        | name               | ordinal | tag     |
      | place        | The walls          |         |         |
      | canon-events | The founding       | 1       |         |
      | canon-events | The siege of walls | 2       | Afsiege |
    When the user relates the universes:
      | universe                     | relation    | other                        |
      | fandom afelm of notesite | merged into | fandom afoak of notesite |
    Then the facts of the universe "fandom afoak of notesite" are:
      | group        | name               | ordinal | tag     |
      | place        | The walls          |         |         |
      | canon-events | The founding       | 1       |         |
      | canon-events | The siege of walls | 2       | Afsiege |
    When the fact "The siege of walls" of the universe "fandom afoak of notesite" is made the tag "nothing" of "notesite"
    And the fact "The walls" of the universe "fandom afoak of notesite" is deleted
    Then the facts of the universe "fandom afoak of notesite" are:
      | group        | name               | ordinal | tag |
      | canon-events | The founding       | 1       |     |
      | canon-events | The siege of walls | 2       |     |

  Scenario: Notes of tags and universes written, read, kept as tags and universes are merged, deleted
    # What an agent keeps in mind of the dictionary (owner, 2026-12-16): of a tag or of a universe, never of both
    Given the extension sends the works of "notesite":
      | work | title      | tags            | annotation         | fandoms     |
      | dn1  | The mirror | dnmirror,dnglass | A glass reflects   | dnelm:Dnelm |
      | dn2  | The echo   | dnecho          | A voice comes back | dnoak:Dnoak |
    And the background has run
    When an agent notes of the dictionary of "notesite":
      | tag      | universe                 | text                                 |
      | dnmirror |                          | The worlds reflected from the true one |
      | dnglass  |                          | A mirror as a thing                  |
      |          | fandom dnelm of notesite | A world of shadows around one castle |
    Then the notes of the tag "dnmirror" of "notesite" and of the universe "fandom dnelm of notesite" are:
      | of           | text                                   |
      | Dnmirror     | The worlds reflected from the true one |
      | the universe | A world of shadows around one castle   |
    And an agent's noting of the dictionary of "notesite" is refused:
      | tag    | universe                 | text          |
      | dnecho | fandom dnoak of notesite | Of both       |
      |        |                          | Of neither    |
      | dnecho |                          |               |
    When the user merges the tag of the site's "dnglass" of "notesite" into that of its "dnmirror" of "notesite"
    And the user relates the universes:
      | universe                 | relation    | other                    |
      | fandom dnelm of notesite | merged into | fandom dnoak of notesite |
    Then the notes of the tag "dnmirror" of "notesite" and of the universe "fandom dnoak of notesite" are:
      | of           | text                                   |
      | Dnmirror     | The worlds reflected from the true one |
      | Dnmirror     | A mirror as a thing                    |
      | the universe | A world of shadows around one castle   |
    When the note "A mirror as a thing" of the tag "dnmirror" of "notesite" is deleted
    Then the notes of the tag "dnmirror" of "notesite" and of the universe "fandom dnoak of notesite" are:
      | of           | text                                   |
      | Dnmirror     | The worlds reflected from the true one |
      | the universe | A world of shadows around one castle   |

  Scenario: Decisions written, listed by their rule, their tag and their kind, one undone
    # Sent as the agents send them, what each decided holding a value of none - the universe of a general tag
    Given the extension sends the works of "notesite":
      | work | title    | tags          | annotation      |
      | dc1  | The lake | dclake,dcpond | A lake and pond |
    When the agents decide of the tags of "notesite":
      | kind       | tags          | rule  | version | why                     | verdict |
      | tagGroup   | dclake        | dc-r1 | 3       | A lake is a place       | agreed  |
      | tagGroup   | dcpond        | dc-r1 | 3       | A pond is a place       |         |
      | tagsMerged | dclake,dcpond | dc-r2 | 3       | A pond is a little lake |         |
    And the decision "A pond is a place" is undone
    Then the decisions of the rule "dc-r1" are:
      | kind     | why               | undone | verdict |
      | tagGroup | A pond is a place | yes    |         |
      | tagGroup | A lake is a place | no     | agreed  |
    And the decisions of the tag "dcpond" of "notesite" are:
      | kind       | why                     | undone | verdict |
      | tagsMerged | A pond is a little lake | no     |         |
      | tagGroup   | A pond is a place       | yes    |         |
    And the decisions of the kind "tagsMerged" are:
      | kind       | why                     | undone | verdict |
      | tagsMerged | A pond is a little lake | no     |         |

  Scenario: An agent's answers said by it, never over the user's; the marks of a character, the agent's and the user's
    Given the user adds the universe "U2" of "fake"
    And the extension sends the works of "notesite":
      | work | title         | tags                        | annotation                            |
      | am1  | The crossing  | amsea                       | The Pilot crosses. The Captain stays. |
      | am2  | The crossing  | amsea                       | The Pilot crosses the sea again.      |
      | am3  | The far shore | amomega,amabo,amgirl,amkind | Another shore                         |
    And the background has run
    And the user sorts the tags of "notesite":
      | tag     | group      |
      | amomega | characters |
      | amabo   | characters |
      | amgirl  | characters |
      | amkind  | characters |
    And the user says on the screens of the tags of "notesite":
      | tag     | says     | what  |
      | amomega | is under | amabo |
    And the user answers on the works "am1" of "notesite":
      | field    | value      | answer |
      | universe | U2 of fake | yes    |
    And the user answers on the works of "notesite":
      | work | field                | value   | answer |
      | am1  | secondary-characters | fake:C2 | yes    |
    # The matcher's answers are its own; one on a character the user answered on is not written
    When a reader says of the work "am1" of "notesite":
      | field      | group | role    | text                      | quote              | part |
      | characters |       | central | The Pilot crosses         | The Pilot crosses. | p0   |
      | characters |       | central | The Captain leads         | The Captain stays. | p0   |
      | pairings   |       |         | The Pilot and the Captain |                    |      |
    And the matcher finds the statement "The Pilot crosses" of the work "am1" of "notesite" said by:
      | fake:C1 |
    And the matcher finds the statement "The Captain leads" of the work "am1" of "notesite" said by:
      | fake:C2 |
    And the matcher finds the statement "The Pilot and the Captain" of the work "am1" of "notesite" said by:
      | pair:fake:C1\|fake:C2 |
    Then the answers on the work "am1" of "notesite" are said by:
      | field                | value                 | by                        |
      | characters           | fake:C1               | ai-notes/matcher-of-tests |
      | secondary-characters | fake:C2               | the user                  |
      | pairings             | pair:fake:C1\|fake:C2 | ai-notes/matcher-of-tests |
    And the work "am1" of "notesite" has of its characters:
      | what     | values  |
      | answered | fake:C1 |
    # Character traits reject dictionary tags, unknown characters and contradictory choices
    When an agent marks the character "fake:C1" of the work "am1" of "notesite" with the characteristics "omega, female"
    Then an agent's marking the character "fake:C1" of the work "am1" of "notesite" with "amsea" is refused: invalidCharacterTrait
    And an agent's marking the character "fake:S1" of the work "am1" of "notesite" with "female" is refused: markOfNoCharacter
    And the marks of the characters of the work "am1" of "notesite" are:
      | field      | value                 | marks                                                                                    |
      | characters | fake:C1               | Pilot: female by ai-notes/matcher-of-tests, Pilot: omega by ai-notes/matcher-of-tests |
      | pairings   | pair:fake:C1\|fake:C2 | Pilot: female by ai-notes/matcher-of-tests, Pilot: omega by ai-notes/matcher-of-tests |
    And an agent's marking the character "fake:C1" of the work "am1" of "notesite" with "alpha, omega" is refused: invalidCharacterTrait
    # The user's marks from a character's chip, an agent's taken back; the agent marking again leaves the user's alone
    When the user marks the characters of the work "am1" of "notesite":
      | field                | value   | mark    | marked |
      | characters           | fake:C1 | male   | yes    |
      | characters           | fake:C1 | female | no     |
      | secondary-characters | fake:C2 | female | yes    |
    And an agent marks the character "fake:C1" of the work "am1" of "notesite" with the characteristics "omega"
    Then the user's marks of the characters of the work "am1" of "notesite" are refused:
      | field      | value   | mark    | marked | refused             |
      | characters | fake:C1 | amkind | yes    | invalidCharacterTrait |
      | tags       | fake:C1 | male   | yes    | markOfNoCharacter   |
    And the marks of the characters of the work "am1" of "notesite" are:
      | field                | value                 | marks                                                                                                |
      | characters           | fake:C1               | Pilot: male by the user, Pilot: omega by ai-notes/matcher-of-tests                               |
      | secondary-characters | fake:C2               | Captain: female by the user                                                                          |
      | pairings             | pair:fake:C1\|fake:C2 | Captain: female by the user, Pilot: male by the user, Pilot: omega by ai-notes/matcher-of-tests |
    # The user's yes on the matcher's answer makes it the user's; a character moved to the secondary keeps its marks
    When the user answers on the works of "notesite":
      | work | field                | value                 | answer |
      | am1  | pairings             | pair:fake:C1\|fake:C2 | yes    |
      | am1  | secondary-characters | fake:C1               | yes    |
    Then the answers on the work "am1" of "notesite" are said by:
      | field                | value                 | by       |
      | pairings             | pair:fake:C1\|fake:C2 | the user |
      | secondary-characters | fake:C1               | the user |
    # Characteristics follow the work and are independent of a dictionary merge.
    When the user says the work "am1" of "notesite" and the work "am2" of "notesite" of "agentbooks" are one work
    And the user says on the screens of the tags of "notesite":
      | tag    | says           | what   |
      | amgirl | is merged into | amkind |
    And the background has run
    Then the marks of the characters of the work "am2" of "notesite" are:
      | field                | value                 | marks                                                                                                |
      | secondary-characters | fake:C1               | Pilot: male by the user, Pilot: omega by ai-notes/matcher-of-tests                               |
      | secondary-characters | fake:C2               | Captain: female by the user                                                                          |
      | pairings             | pair:fake:C1\|fake:C2 | Captain: female by the user, Pilot: male by the user, Pilot: omega by ai-notes/matcher-of-tests |

  Scenario: A matcher replaces several findings of one field together, keeping other evidence and the owner's word
    Given the extension sends the works of "notesite":
      | work | title     | tags                              | annotation                  |
      | ab1  | The shore | absea,abwave,abfog,abrock,abrain | Waves strike the rocks.     |
    And the background has run
    And the user says on the screens of the tags of "notesite":
      | tag    | says     | what  |
      | abwave | is under | absea |
    And the user answers on the works of "notesite":
      | work | field | value | answer |
      | ab1  | tags  | abfog | yes    |
    When a reader says of the work "ab1" of "notesite":
      | field    | group | text              |
      | tags     | place | A rocky beach     |
      | tags     | place | Waves break       |
      | tags     | place | A clear sky       |
      | universe |       | The sea kingdom   |
    And the matcher finds the statement "A rocky beach" of the work "ab1" of "notesite" said by:
      | abrock |
    # A rejected batch neither changes the first statement nor answers on the work.
    Then the matcher's batch for the work "ab1" of "notesite" is refused with 404 notFound:
      | text              | values |
      | Waves break       | abwave |
      | missing statement |        |
    And the matcher's batch for the work "ab1" of "notesite" is refused with 400 badRequest:
      | text        | values |
      | Waves break | abwave |
      | Waves break | abrock |
    And the matcher's batch for the work "ab1" of "notesite" is refused with 400 badRequest:
      | text            | values |
      | Waves break     | abwave |
      | The sea kingdom |        |
    And the matcher's batch for the work "ab1" of "notesite" is refused with 400 badRequest:
      | text        | values | rules out | why      |
      | Waves break | abwave |           |          |
      | A clear sky |        | abwave    | No waves |
    And the matcher's batch for the work "ab1" of "notesite" is refused with 409 tagImplied:
      | text        | values | rules out | why    |
      | Waves break | abwave |           |        |
      | A clear sky |        | absea     | No sea |
    And the answers on the work "ab1" of "notesite" are said by:
      | field | value  | by     | answer |
      | tags  | abwave | nobody | none   |
      | tags  | absea  | nobody | none   |
    And the statements of the work "ab1" of "notesite" are:
      | text            | values | rules out |
      | A rocky beach   | Abrock |           |
      | Waves break     |        |           |
      | A clear sky     |        |           |
      | The sea kingdom |        |           |
    When the matcher answers one field of the work "ab1" of "notesite" in one batch:
      | text        | values         | rules out | why          | proposed |
      | A clear sky |                | abrain    | No rain      | Blue sky |
      | Waves break | abwave, abrock | abfog     | Clear water  |          |
    And the matcher answers one field of the work "ab1" of "notesite" in one batch:
      | text        | values         | rules out | why          | proposed |
      | A clear sky |                | abrain    | No rain      | Blue sky |
      | Waves break | abwave, abrock | abfog     | Clear water  |          |
    Then the answers on the work "ab1" of "notesite" are said by:
      | field | value  | by                        | answer |
      | tags  | abwave | ai-notes/matcher-of-tests | yes    |
      | tags  | abrain | ai-notes/matcher-of-tests | no     |
      | tags  | abfog  | the user                  | yes    |
    When the matcher answers one field of the work "ab1" of "notesite" in one batch:
      | text        | values |
      | A clear sky |        |
      | Waves break |        |
    Then the answers on the work "ab1" of "notesite" are said by:
      | field | value  | by                        | answer |
      | tags  | abwave | nobody                    | none   |
      | tags  | abrain | nobody                    | none   |
      | tags  | abrock | ai-notes/matcher-of-tests | yes    |
      | tags  | abfog  | the user                  | yes    |

  Scenario: A batch can rule out a parent only when it withdraws the last agent answer supporting the child
    Given the extension sends the works of "notesite":
      | work | title       | tags            | annotation                         |
      | aw1  | The message | awclinic,awward | They speak of a ward on the phone. |
    And the background has run
    And the user says on the screens of the tags of "notesite":
      | tag    | says     | what     |
      | awward | is under | awclinic |
    When a reader says of the work "aw1" of "notesite":
      | field | group | text                  |
      | tags  | place | A call about the ward |
      | tags  | place | A second call         |
    And the matcher answers one field of the work "aw1" of "notesite" in one batch:
      | text                  | values |
      | A call about the ward | awward |
      | A second call         | awward |
    Then the matcher's batch for the work "aw1" of "notesite" is refused with 409 tagImplied:
      | text                  | values | rules out | why                |
      | A call about the ward |        | awclinic  | Both calls at home |
    When the matcher answers one field of the work "aw1" of "notesite" in one batch:
      | text                  | values | rules out | why                |
      | A call about the ward |        | awclinic  | Both calls at home |
      | A second call         |        |           |                    |
    Then the answers on the work "aw1" of "notesite" are said by:
      | field | value    | by                        | answer |
      | tags  | awclinic | ai-notes/matcher-of-tests | no     |
    And the statements of the work "aw1" of "notesite" are:
      | text                  | values | rules out                    |
      | A call about the ward |        | Awclinic: Both calls at home |
      | A second call         |        |                              |
    # Ruling out the clinic hides the ward. Clear that answer to check the old approval is gone.
    When the matcher answers one field of the work "aw1" of "notesite" in one batch:
      | text                  | values |
      | A call about the ward |        |
    Then the answers on the work "aw1" of "notesite" are said by:
      | field | value    | by     | answer |
      | tags  | awward   | nobody | none   |
      | tags  | awclinic | nobody | none   |
    When the matcher answers one field of the work "aw1" of "notesite" in one batch:
      | text                  | values |
      | A call about the ward | awward |
    And the user answers on the works of "notesite":
      | work | field | value  | answer |
      | aw1  | tags  | awward | yes    |
    Then the matcher's batch for the work "aw1" of "notesite" is refused with 409 tagImplied:
      | text                  | values | rules out | why                |
      | A call about the ward |        | awclinic  | Both calls at home |
    And the answers on the work "aw1" of "notesite" are said by:
      | field | value    | by       | answer |
      | tags  | awward   | the user | yes    |
      | tags  | awclinic | nobody   | none   |

  Scenario: An agent's word that a work has not a value, ruled out by a statement with why, never over the user's
    Given the extension sends the works of "notesite":
      | work | title    | tags                              | annotation                                   |
      | ar1  | The calm | arsea,arstorm,arcalm,arwave,arfog | The sea is calm all along. Waves roll softly. |
    And the background has run
    And the user says on the screens of the tags of "notesite":
      | tag    | says     | what  |
      | arwave | is under | arsea |
    And the user answers on the works of "notesite":
      | work | field | value | answer |
      | ar1  | tags  | arfog | yes    |
    When a reader says of the work "ar1" of "notesite":
      | field | group | role | text                     | quote                      | part |
      | tags  | place |      | The sea is calm          | The sea is calm all along. | p0   |
      | tags  | place |      | Waves roll               | Waves roll softly.         | p0   |
      | tags  | harm  |      | A storm rises at the end |                            |      |
    # A statement rules values out, each with why: the work has them not by the matcher's word, crossed out on the
    # screen of the work and on the site's page with the quiet mark of an agent; one the user answered on stays the user's
    And the matcher finds the statement "The sea is calm" of the work "ar1" of "notesite" said by:
      | arcalm    |         |                                     |
      | rules out | arstorm | No storm: the sea is calm all along |
      | rules out | arfog   | The air is clear                    |
    And the matcher finds the statement "Waves roll" of the work "ar1" of "notesite" said by:
      | arwave |
    Then the statements of the work "ar1" of "notesite" are:
      | text                     | values | rules out                                                             |
      | The sea is calm          | Arcalm | Arstorm: No storm: the sea is calm all along, Arfog: The air is clear |
      | Waves roll               | Arwave |                                                                       |
      | A storm rises at the end |        |                                                                       |
    And the answers on the work "ar1" of "notesite" are said by:
      | field | value   | by                        | answer |
      | tags  | arcalm  | ai-notes/matcher-of-tests | yes    |
      | tags  | arstorm | ai-notes/matcher-of-tests | no     |
      | tags  | arfog   | the user                  | yes    |
    # A tag ruled out above one the work has by an answer is refused, nothing answered nor kept
    And the matcher's finding the statement "The sea is calm" of the work "ar1" of "notesite" is refused: tagImplied
      | arcalm    |       |                    |
      | rules out | arsea | No sea in the work |
    # The agent changes its own word; the user's yes or no makes it the user's, and the agent says nothing over it
    When the matcher finds the statement "A storm rises at the end" of the work "ar1" of "notesite" said by:
      | arstorm |
    Then the answers on the work "ar1" of "notesite" are said by:
      | field | value   | by                        | answer |
      | tags  | arstorm | ai-notes/matcher-of-tests | yes    |
    When the user answers on the works of "notesite":
      | work | field | value   | answer |
      | ar1  | tags  | arstorm | no     |
    And the matcher finds the statement "A storm rises at the end" of the work "ar1" of "notesite" said by:
      | arstorm |
    Then the answers on the work "ar1" of "notesite" are said by:
      | field | value   | by       | answer |
      | tags  | arstorm | the user | no     |
    # A value a statement is found saying or ruling out no more, which no other statement of the work names: the agent's
    # answer on it taken back, the user's left as it is; a statement deleted takes back so what it alone named
    When the matcher finds the statement "The sea is calm" of the work "ar1" of "notesite" said by:
      | arwave |
    Then the answers on the work "ar1" of "notesite" are said by:
      | field | value  | by                        | answer |
      | tags  | arcalm | nobody                    | none   |
      | tags  | arfog  | the user                  | yes    |
      | tags  | arwave | ai-notes/matcher-of-tests | yes    |
    When the statement "The sea is calm" of the work "ar1" of "notesite" is deleted
    Then the answers on the work "ar1" of "notesite" are said by:
      | field | value  | by                        | answer |
      | tags  | arwave | ai-notes/matcher-of-tests | yes    |
    When the statement "Waves roll" of the work "ar1" of "notesite" is deleted
    Then the answers on the work "ar1" of "notesite" are said by:
      | field | value  | by     | answer |
      | tags  | arwave | nobody | none   |

  Scenario: An agent makes a tag of its group, its universes and the tags above it, the agent's till the user's word on it
    Given the user adds the universe "U2" of "fake"
    And the extension sends the works of "notesite":
      | work | title       | tags             | annotation                     |
      | ak1  | The harbour | akport,akweather | The ships wait in the harbour. |
    And the background has run
    And the user sorts the tags of "notesite":
      | tag       | group |
      | akport    | place |
      | akweather | place |
    And the user makes the tag "akport" of "notesite" of the universe "U2 of fake": 0 tags under it go with it
    # Made whole, with who made it: its universes bound by the agent; one under a tag of a universe of that universe
    When an agent makes the tags of "notesite":
      | name          | group | universes  | above     |
      | Ak east dock  | place | U2 of fake | akport    |
      | Ak calm water | place |            | akweather |
    Then the tags made are shown:
      | name          | group | universes                               | above     | made                      |
      | Ak east dock  | place | U2 of fake by ai-notes/matcher-of-tests | Akport    | ai-notes/matcher-of-tests |
      | Ak calm water | place |                                         | Akweather | ai-notes/matcher-of-tests |
    # Refused, nothing made: a name there is already, any case; a general tag under a tag of a universe; a universe or
    # a group that is none
    And an agent's making the tags of "notesite" is refused:
      | name         | group   | universes  | above  | refused                     |
      | ak EAST dock | place   |            |        | 409 tagNamed                |
      | Ak quay      | place   |            | akport | 400 tagGeneralUnderUniverse |
      | Ak quay      | place   | u:999999   |        | 404 noSuchUniverse          |
      | Ak quay      | nowhere | U2 of fake |        | 400 badRequest              |
    When an agent makes the tags of "notesite":
      | name    | group | universes  | above |
      | Ak quay | place | U2 of fake |       |
    # An agent's placing a tag it made leaves it the agent's
    And an agent puts the tag made "Ak quay" of "notesite" under "Ak east dock"
    # The work answered on a tag made by a statement, as on any tag
    And a reader says of the work "ak1" of "notesite":
      | field | group | role | text                            | quote                          | part |
      | tags  | place |      | The ships wait at the east dock | The ships wait in the harbour. | p0   |
    And the matcher finds the statement "The ships wait at the east dock" of the work "ak1" of "notesite" said by:
      | Ak east dock |
    Then the work "ak1" of "notesite" has of its tags:
      | what     | values       |
      | answered | Ak east dock |
      | shown    | Akport       |
    # The user's word on a tag made makes it the user's
    When the user names the tag made "Ak calm water" "Ak still water"
    Then the tags made are shown:
      | name           | group | universes                               | above     | made                      |
      | Ak still water | place |                                         | Akweather | the user                  |
      | Ak east dock   | place | U2 of fake by ai-notes/matcher-of-tests | Akport    | ai-notes/matcher-of-tests |
      | Ak quay        | place | U2 of fake by ai-notes/matcher-of-tests | Ak east dock         | ai-notes/matcher-of-tests |

  Scenario: A dictionary edit preserves the maker of each existing tag and records who split off a new one
    Given the extension sends the works of "notesite":
      | work   | title        | tags      | annotation                 |
      | akedit | A quiet pier | aklanding | Ships gather by the pier.  |
    And the background has run
    When an agent makes the tags of "notesite":
      | name        | group  | universes | above |
      | Ak seashore | themes |           |       |
    And a second agent sorts and renames "Ak seashore" to "Ak pier" and binds and unbinds a catalogue entry
    And a second agent moves "aklanding" of "notesite" to "Ak pier" and splits it off as "Ak slip"
    Then the tags made are shown:
      | name    | group | universes | above | made                      |
      | Ak pier | place |           |       | ai-notes/matcher-of-tests |
      | Ak slip | misc  |           |       | ai-notes/editor-of-tests  |
    When the user names the tag made "Ak pier" "Ak jetty"
    And a second agent sorts and renames "Ak jetty" to "Ak dock" and binds and unbinds a catalogue entry
    Then the tags made are shown:
      | name    | group | universes | above | made     |
      | Ak dock | place |           |       | the user |

  Scenario: An agent sets a work's universes, a crossover's second one beside the first, never over the user's word
    Given the user adds the universe "U2" of "fake"
    And the user adds the universe "U3" of "fake"
    And the extension sends the works of "notesite":
      | work | title      | tags  | annotation                         |
      | au1  | Two waters | ausea | The fleet sails into the deep sea. |
    And the user answers on the works "au1" of "notesite":
      | field    | value      | answer |
      | universe | U2 of fake | yes    |
    When a reader says of the work "au1" of "notesite":
      | field    | group | role | text                       | quote | part |
      | universe |       |      | The fleet of ships sails   |       |      |
      | universe |       |      | The divers of the deep sea |       |      |
    And the matcher finds the statement "The fleet of ships sails" of the work "au1" of "notesite" said by:
      | U2 of fake |
    And an agent says of the work "au1" of "notesite" that its "universe" are "all named"
    # A crossover discovered later can still be added without reopening the field.
    And the matcher answers one field of the work "au1" of "notesite" in one batch:
      | text                       | values     |
      | The fleet of ships sails   | U2 of fake |
      | The divers of the deep sea | U3 of fake |
    Then the fields of the work "au1" of "notesite" named whole are said by:
      | field    | by                        |
      | universe | ai-notes/matcher-of-tests |
    And the statements of the work "au1" of "notesite" are:
      | field    | text                       | values   |
      | universe | The fleet of ships sails   | Fleet    |
      | universe | The divers of the deep sea | Deep sea |
    And the answers on the work "au1" of "notesite" are said by:
      | field    | value      | by                        | answer |
      | universe | U2 of fake | the user                  | yes    |
      | universe | U3 of fake | ai-notes/matcher-of-tests | yes    |
    And the work "au1" of "notesite" has of its universe:
      | what     | values                 |
      | answered | U2 of fake, U3 of fake |
    # A universe that is none refused, nothing answered nor kept
    And the matcher's finding the statement "The divers of the deep sea" of the work "au1" of "notesite" is refused as of none: noSuchUniverse
      | u:999999 |
    # The user's no makes it the user's, and the agent says nothing over it
    When the user answers on the works "au1" of "notesite":
      | field    | value      | answer |
      | universe | U3 of fake | no     |
    And the matcher finds the statement "The divers of the deep sea" of the work "au1" of "notesite" said by:
      | U3 of fake |
    Then the answers on the work "au1" of "notesite" are said by:
      | field    | value      | by       | answer |
      | universe | U3 of fake | the user | no     |

  Scenario: An agent says a field's values are all named, the agent's till the user's word on it, never over the user's
    Given the extension sends the works of "notesite":
      | work | title     | tags   | annotation                      |
      | ac1  | The tower | actown | The guard climbs the old tower. |
    # Said by the agent, the mark is the agent's, alike on the screen of the work and on the site's page
    When an agent says of the work "ac1" of "notesite" that its "secondary-characters" are "all named"
    And an agent says of the work "ac1" of "notesite" that its "pairings" are "all named"
    Then the fields of the work "ac1" of "notesite" named whole are said by:
      | field                | by                        |
      | secondary-characters | ai-notes/matcher-of-tests |
      | pairings             | ai-notes/matcher-of-tests |
      | characters           | nobody                    |
    # The agent takes back its own
    When an agent says of the work "ac1" of "notesite" that its "pairings" are "not all named"
    Then the fields of the work "ac1" of "notesite" named whole are said by:
      | field    | by     |
      | pairings | nobody |
    # The user's mark the agent neither says anew nor takes back
    When the user answers on the works "ac1" of "notesite":
      | field      | value | answer    |
      | characters |       | all named |
    And an agent says of the work "ac1" of "notesite" that its "characters" are "all named"
    And an agent says of the work "ac1" of "notesite" that its "characters" are "not all named"
    Then the fields of the work "ac1" of "notesite" named whole are said by:
      | field      | by       |
      | characters | the user |
    # The user's word on the agent's mark makes it the user's; taken back by the user, it is no one's
    When the user answers on the works "ac1" of "notesite":
      | field                | value | answer    |
      | secondary-characters |       | all named |
    And an agent says of the work "ac1" of "notesite" that its "secondary-characters" are "not all named"
    Then the fields of the work "ac1" of "notesite" named whole are said by:
      | field                | by       |
      | secondary-characters | the user |
    When the user answers on the works "ac1" of "notesite":
      | field                | value | answer        |
      | secondary-characters |       | not all named |
    Then the fields of the work "ac1" of "notesite" named whole are said by:
      | field                | by     |
      | secondary-characters | nobody |

  Scenario: The character a statement was found saying merged into another: the statement says the one kept
    Given the user adds the universe "U6" of "fake"
    And the extension sends the works of "notesite":
      | work | title     | tags   | annotation                    |
      | mk1  | The owl   | mkcity | The Night Owl leaps at night. |
    And the user answers on the works "mk1" of "notesite":
      | field      | value      | answer |
      | universe   | U6 of fake | yes    |
      | characters | fake:M2    | no     |
    When a reader says of the work "mk1" of "notesite":
      | field      | group | role    | text                    | quote                         | part |
      | characters |       | central | The Night Owl leaps     | The Night Owl leaps at night. | p0   |
      | pairings   |       |         | The Night Owl and Nora  |                               |      |
    And the matcher finds the statement "The Night Owl leaps" of the work "mk1" of "notesite" said by:
      | fake:M1 |
    And the matcher finds the statement "The Night Owl and Nora" of the work "mk1" of "notesite" said by:
      | pair:fake:M1\|fake:M3 |
    # The hero and the person behind the mask one, the user saying which: the statements and the answers of the one
    # kept, of a work answered on both the newest standing - the matcher's yes after the user's no
    When the user says the character "M2" of the entry "U6" of "fake" is the character
    Then the statements of the work "mk1" of "notesite" are:
      | field      | text                   | values                |
      | characters | The Night Owl leaps    | Owen Hart             |
      | pairings   | The Night Owl and Nora | Owen Hart / Nora Vale |
    And the answers on the work "mk1" of "notesite" are said by:
      | field      | value                 | by                        | answer |
      | characters | fake:M2               | ai-notes/matcher-of-tests | yes    |
      | pairings   | pair:fake:M2\|fake:M3 | ai-notes/matcher-of-tests | yes    |

  Scenario: A statement of a field of words matched: the work answered on by the value's word
    Given the extension sends the works of "notesite":
      | work | title     | tags   | annotation          |
      | kw1  | The world | kwtale | A world of its own. |
    When a reader says of the work "kw1" of "notesite":
      | field | group | role | text                  | quote | part |
      | kind  |       |      | A world of its own    |       |      |
    And the matcher finds the statement "A world of its own" of the work "kw1" of "notesite" said by:
      | original |
    Then the answers on the work "kw1" of "notesite" are said by:
      | field | value    | by                        | answer |
      | kind  | original | ai-notes/matcher-of-tests | yes    |
