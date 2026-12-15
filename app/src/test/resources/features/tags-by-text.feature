@ci
Feature: The tags a work's own text says, and the user's answers on them
  The tags a work's text says are listed each with the place that says it - its best span of the pieces of the windows
  of a chapter closest to the tag, read as they are asked, as the search finds the place of a line, the words of its
  name marked. The user answers on the place itself, by the
  hash of its text: not enough - the place offered for the tag no more, another of it offered, nothing learnt -, yes -
  the tag the work's, offered no more -, wrong; of the answers of both kinds the model is fitted. A tag above one the
  work has, or under one it has not, is never asked. Of the content type of the pieces and its site ("piecesite"): a
  centre of the windows learnt sets every chapter of its type to be encoded anew.

  # First of the feature: of the model not fitted yet, the tags are listed by how close they are, not by its chances
  Scenario: A tag merged into another, the answers on the places of its text moved with it
    Given the site "piecesite" has the works:
      | work | title         | tags      |
      | tt5  | Basilisks     | basilisks |
      | tt6  | More basilisk | basilisks |
      | tt7  | Drakes        | drakes    |
      | tt8  | A cave        |           |
      | tt4  | A long road   |           |
    And the work "tt4" of "piecesite" has 55 chapters of 210 words of no tag's name
    And the work "tt8" of "piecesite" has the chapters:
      """
      The road was long, and the travellers walked it for days through the rain and the wind, past villages and farms and forests and the nests of basilisks, their boots wet and their packs heavy, saying little to one another as the miles went by.

      Basilisks crawled over the castle, basilisks everywhere: the great basilisks of the north circled the towers, staring at the walls, and the little basilisks of the hills followed them, hissing, while the guards hid.
      """
    When the background has run
    # Of the tag merged, an answer on the place the tag kept is offered at: that tag still offered there
    And the user answers on the tags by the text of the work "tt8" of "piecesite" at the places of others:
      | tag    | at        | answer     |
      | drakes | Basilisks | not enough |
    Then the window of the tags by the text of the work "tt8" of "piecesite" shows:
      | tag       | place                |
      | Basilisks | the one answered on |
    # Merged, the answer is the tag kept's: the place offered for it no more
    When the user says on the screens of the tags of "piecesite":
      | tag    | says           | what      |
      | drakes | is merged into | basilisks |
    And the background has run
    Then the window of the tags by the text of the work "tt8" of "piecesite" shows:
      | tag       | place                            |
      | Basilisks | another than the one answered on |

  Scenario: The tags the text says, each with its place, and the user's three answers on them
    # Works the site gives tags: the tags' names are what the text is held against
    Given the site "piecesite" has the works:
      | work | title       | tags           |
      | tt1  | Wyverns     | wyverns,cosmos |
      | tt2  | Galleons    | galleons       |
      | tt3  | A tale      |                |
      | tt4  | A long road |                |
    # Chapters enough for the centre of the windows to be learnt of
    And the work "tt4" of "piecesite" has 55 chapters of 210 words of no tag's name
    And the work "tt3" of "piecesite" has the chapters:
      """
      The road was long, and the travellers walked it for days through the rain and the wind, past villages and farms and forests and the nests of wyverns, their boots wet and their packs heavy, saying little to one another as the miles went by.

      Wyverns flew over the castle, wyverns everywhere: the great wyverns of the north circled the towers, breathing fire on the walls, and the little wyverns of the hills followed them, screeching, while the guards hid.

      Galleons sailed among the stars, galleons of cosmos with silver hulls, carrying their crews from one star to the next, and the galleons of the fleet kept watch at the edge of the system, waiting for the galleons of the enemy.
      """
    When the background has run
    Then the window of the tags by the text of the work "tt3" of "piecesite" shows:
      | tag     | place     | marked  | chance |
      | Wyverns | a chapter | wyverns | none   |
    # Not enough: the place offered for the tag no more, nothing learnt; another place of it offered
    When the user answers on the tags by the text of the work "tt3" of "piecesite":
      | tag     | answer     | told    |
      | Wyverns | not enough | nothing |
    Then the window of the tags by the text of the work "tt3" of "piecesite" shows:
      | tag     | place                            |
      | Wyverns | another than the one answered on |
    # The answer is on the place itself: words put before every chapter, its pieces moved, it stays not offered
    Given the work "tt3" of "piecesite" has the chapters:
      """
      A new beginning. The road was long, and the travellers walked it for days through the rain and the wind, past villages and farms and forests and the nests of wyverns, their boots wet and their packs heavy, saying little to one another as the miles went by.

      A new beginning. Wyverns flew over the castle, wyverns everywhere: the great wyverns of the north circled the towers, breathing fire on the walls, and the little wyverns of the hills followed them, screeching, while the guards hid.

      A new beginning. Galleons sailed among the stars, galleons of cosmos with silver hulls, carrying their crews from one star to the next, and the galleons of the fleet kept watch at the edge of the system, waiting for the galleons of the enemy.
      """
    Then the window of the tags by the text of the work "tt3" of "piecesite" shows:
      | tag     | place                   |
      | Wyverns | not the one answered on |
    # Yes: the tag is the work's, told the page at once, offered no more
    When the user answers on the tags by the text of the work "tt3" of "piecesite":
      | tag      | answer | told      |
      | Galleons | yes    | it has it |
    Then the user's words on the tags of the work "tt3" of "piecesite" are:
      | galleons | yes |
    And the window of the tags by the text of the work "tt3" of "piecesite" shows:
      | tag      | place     |
      | Galleons | none      |
      | Cosmos   | a chapter |
    # A tag above one the work has, it has: not asked, the page told so by the answer
    When the user says on the screens of the tags of "piecesite":
      | tag    | says     | what     |
      | cosmos | is above | galleons |
    Then the window of the tags by the text of the work "tt3" of "piecesite" shows:
      | tag    | place |
      | Cosmos | none  |
    When the user answers on the works of "piecesite":
      | work | field | value    | answer |
      | tt3  | tags  | galleons | yes    |
    Then the answer on the tags of the work of "piecesite" tells:
      | cosmos | had by it |
    # A tag under one the work has not, it has not either
    When the user says on the screens of the tags of "piecesite":
      | tag    | says            | what     |
      | cosmos | is unrelated to | galleons |
    Then the window of the tags by the text of the work "tt3" of "piecesite" shows:
      | tag     | place  |
      | Wyverns | listed |
    When the user says on the screens of the tags of "piecesite":
      | tag    | says     | what    |
      | cosmos | is above | wyverns |
    And the user answers on the works of "piecesite":
      | work | field | value  | answer |
      | tt3  | tags  | cosmos | no     |
    Then the answer on the tags of the work of "piecesite" tells:
      | wyverns | shown no more |
    And the window of the tags by the text of the work "tt3" of "piecesite" shows:
      | tag     | place |
      | Wyverns | none  |
    When the user answers on the works of "piecesite":
      | work | field | value  | answer     |
      | tt3  | tags  | cosmos | taken back |
    And the user says on the screens of the tags of "piecesite":
      | tag    | says            | what    |
      | cosmos | is unrelated to | wyverns |
    # Wrong: of answers of both kinds the model is fitted, every tag offered with its chance
    And the user answers on the tags by the text of the work "tt3" of "piecesite":
      | tag    | answer |
      | Cosmos | wrong  |
    When the background has run
    Then the window of the tags by the text of the work "tt3" of "piecesite" shows:
      | tag     | chance |
      | Wyverns | some   |
    # No such place: nothing kept
    When the user answers on the tags by the text of the work "tt3" of "piecesite":
      | tag     | answer                      | told    |
      | Wyverns | yes at a place there is not | refused |
