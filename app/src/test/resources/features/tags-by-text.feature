Feature: The tags a work's own text says, and the user's answers on them
  The tags a work's text says are listed each with the place that says it - its best span of the pieces of a chapter,
  as the search finds the place of a line, the words of its name marked. The user answers on the place itself, by the
  hash of its text: not enough - the place offered for the tag no more, another of it offered, nothing learnt -, yes -
  the tag the work's, offered no more -, wrong; of the answers of both kinds the model is fitted. A tag above one the
  work has, or under one it has not, is never asked. Of the content type of the pieces and its site ("piecesite"): a
  projection of the pieces learnt sets every stage of every work of its type at nought.

  Scenario: The tags the text says, each with its place, and the user's three answers on them
    # Works the site gives tags: the tags' names are what the text is held against
    Given the site "piecesite" has the work "tt1" titled "Wyverns" of the tags "wyverns,cosmos"
    And the site "piecesite" has the work "tt2" titled "Galleons" of the tags "galleons"
    And the site "piecesite" has the work "tt3" titled "A tale" of the tags ""
    And the site "piecesite" has the work "tt4" titled "A long road" of the tags ""
    # Chapters enough for the projection of the pieces to be learnt of: a piece a word, 200 of a chapter read
    And the work "tt4" of "piecesite" has 55 chapters of 210 words of no tag's name
    And the work "tt3" of "piecesite" has the chapters of the road, of the wyverns and of the galleons
    When the projection of the pieces of "pieces" is learnt
    And the texts and the tags of "piecesite" are made, as after the quiet
    Then the tags the text of the work "tt3" of "piecesite" says are listed, of no model fitted
    And of the work "tt3" of "piecesite" its tag "Wyverns" is quoted of a chapter, the words "wyverns" marked
    # Not enough: the place offered for the tag no more, nothing learnt; another place of it offered
    When the user answers "not enough" on the place of the tag "Wyverns" of the work "tt3" of "piecesite"
    Then that answer made nothing of the facet
    And of the work "tt3" of "piecesite" its tag "Wyverns" is offered of another place
    # The answer is on the place itself: words put before it, its pieces moved, it stays not offered
    When words are put before the place answered on of the tag "Wyverns" of the work "tt3" of "piecesite"
    Then of the work "tt3" of "piecesite" the place answered on of its tag "Wyverns" is offered no more
    # Yes: the tag is the work's, told the page at once, offered no more
    When the user answers "yes" on the place of the tag "Galleons" of the work "tt3" of "piecesite"
    Then the work "tt3" of "piecesite" is told and kept to have its tag "Galleons"
    And the text of the work "tt3" of "piecesite" offers its tag "Galleons" no more
    And the text of the work "tt3" of "piecesite" offers its tag "Cosmos"
    # A tag above one the work has, it has: not asked, the page told so by the answer
    When the user puts the tag "galleons" of "piecesite" under its tag "cosmos"
    Then the text of the work "tt3" of "piecesite" offers its tag "Cosmos" no more
    When the user says the work "tt3" of "piecesite" has the tag "Galleons", told it has "Cosmos" by it
    And the user takes the tag "galleons" of "piecesite" from under its tag "cosmos"
    # A tag under one the work has not, it has not either
    Then the text of the work "tt3" of "piecesite" offers its tag "Wyverns"
    When the user puts the tag "wyverns" of "piecesite" under its tag "cosmos"
    And the user says the work "tt3" of "piecesite" has not the tag "Cosmos", told "Wyverns" is shown no more
    Then the text of the work "tt3" of "piecesite" offers its tag "Wyverns" no more
    When the user takes back the word on the tag "Cosmos" of the work "tt3" of "piecesite"
    And the user takes the tag "wyverns" of "piecesite" from under its tag "cosmos"
    # Wrong: of answers of both kinds the model is fitted, every tag offered with its chance
    And the user answers "wrong" on the place of the tag "Cosmos" of the work "tt3" of "piecesite"
    Then that answer is taken
    When the model of the tags by the texts is fitted
    Then the tags the text of the work "tt3" of "piecesite" says are listed by the model, each with its chance
    # No such place: nothing kept
    And answering yes on the tag "Wyverns" of the work "tt3" of "piecesite" at a place there is not is refused
