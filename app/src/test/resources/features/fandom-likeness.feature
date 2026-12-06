Feature: The likeness of the fandoms' names, learnt again when it is due
  The likeness of the fandoms' names is learnt again at once of the user's word on the universes; of what changed by no
  word of the user's — the names of the sites' fandoms encoded, what a site tells of its fandoms — it is counted beside
  the likeness, and learnt again once they come to a hundredth of the universes it was learnt of, the count let go
  then. On the page of the models: learnt when the user asks, the ways a site's fandom is read compared when asked, and
  the way the universes alike one are found by chosen, an unknown one refused.

  Scenario: What changed by no word of the user's is counted, and learnt once it is a hundredth of the universes
    Given the likeness of the fandoms' names kept as learnt of 1000 universes
    When the names of 9 sites' fandoms are encoded anew
    Then the likeness of the fandoms' names is not to be learnt, 9 changes counted
    When a site tells of its fandoms between them
    Then the likeness of the fandoms' names is to be learnt
    When the background has run
    Then the likeness of the fandoms' names counts no change

  Scenario: The user's word on the universes is learnt at once
    Given the likeness of the fandoms' names kept as learnt of 1000 universes
    When the user says a word on the universes
    Then the likeness of the fandoms' names is to be learnt
    And the background has run

  Scenario: The page of the models shows the likeness, learns it and compares the ways when asked, a way chosen kept
    Given the background has run
    # The synonyms, of none chosen
    Then the page of the models shows the way "SYNONYMS" a site's fandom is read
    When the user has the likeness of the fandoms' names learnt
    And the user compares the ways a site's fandom is read
    Then the comparison of the ways a site's fandom is read ended, every way measured
    And choosing the way "NONE" a site's fandom is read is refused
    When the user chooses the way "NAMES" a site's fandom is read
    Then the page of the models shows the way "NAMES" a site's fandom is read
