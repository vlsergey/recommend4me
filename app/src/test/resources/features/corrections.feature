Feature: The user's word on a work's fields
  The user corrects a field of a work — its title, a text, a number its site keeps — over the site's word, which stays as
  it was, and takes the correction back. A field the site does not keep is refused. A value of a field is added by its
  name or picked of those found by a piece of it: a name the dictionary has not is a value of its own, but of a field of
  the dictionary's entries alone. A universe is answered on by its number or found by its name, never as a value of
  any field (owner, 2026-12-10: "the universes are numbers, normative"). Of the content type of two sites ("penned").

  Scenario: A title the user corrects is the work's title till taken back, a field of no site refused
    Given the extension sends the works of "penneda":
      | work |
      | fc1  |
    When the user corrects the work "fc1" of "penneda":
      | title | The tale told right |
    Then the fields of the work "fc1" of "penneda" show:
      | field | value               | said by  |
      | title | The tale told right | the user |
    When the user corrects the work "fc1" of "penneda":
      | title | taken back |
    Then the fields of the work "fc1" of "penneda" show:
      | field | value         | said by  |
      | title | A tale of fc1 | the site |
    And correcting the work "fc1" of "penneda" is refused:
      | number:nothing |

  Scenario: A text the user corrects is shown as the user's word, the site's text kept beside it
    Given the extension sends the works of "penneda":
      | work | annotation |
      | fc2  | A tale     |
    When the user corrects the work "fc2" of "penneda":
      | text:annotation | A tale told right |
    Then the fields of the work "fc2" of "penneda" show:
      | field           | value             | said by  | site's |
      | text:annotation | A tale told right | the user | A tale |
    And correcting the work "fc2" of "penneda" is refused:
      | text:nothing |

  Scenario: A character the dictionary has not is added by its name, found by a piece of it, and paired with another
    Given the extension sends the works of "penneda":
      | work |
      | fv1  |
      | fv2  |
      | fv3  |
      | fv6  |
    When the user answers on the works of "penneda":
      | work | field      | value        | answer |
      | fv1  | characters | Captain Nemo | yes    |
    # Named again, the character made up before
    And the user answers on the works of "penneda":
      | work | field      | value        | answer |
      | fv2  | characters | captain nemo | yes    |
    Then the "characters" of "penneda" found by "nemo" are "Captain Nemo" of 2 works
    # A pairing is of two characters: the other one named first, as the field of the characters names it
    When the user answers on the works of "penneda":
      | work | field      | value    | answer |
      | fv6  | characters | Ned Land | yes    |
    And the user answers on the works of "penneda":
      | work | field    | value                       | answer  |
      | fv1  | pairings | pair:captain nemo\|ned land | yes     |
      | fv2  | pairings | pair:captain nemo\|ned land | yes     |
      | fv3  | pairings | pair:captain nemo\|ned land | unclear |
      | fv6  | pairings | pair:captain nemo\|ned land | unclear |
    Then the pairing "pair:captain nemo|ned land" shows:
      | name         | Captain Nemo / Ned Land |
      | said of      | 2 works                 |
      | not clear of | 2 works                 |
    # Said of works of both sites: the models of the pairings of both learn it, weighed by the larger
    Given the extension sends the works of "pennedb":
      | work |
      | fv7  |
      | fv8  |
    When the user answers on the works of "pennedb":
      | work | field    | value                       | answer |
      | fv7  | pairings | pair:captain nemo\|ned land | yes    |
      | fv8  | pairings | pair:captain nemo\|ned land | yes    |
    And the background has run
    Then the pairing "pair:captain nemo|ned land" shows:
      | weighed by the models of the sites | yes |

  Scenario: A universe is added by its name, a name of no universe refused; a character of it found by its name
    Given the user adds the universe "U1" of "fake"
    And the extension sends the works of "pennedb":
      | work |
      | fv4  |
    When the user answers on the works of "pennedb":
      | work | field    | value       | answer |
      | fv4  | universe | Space opera | typed  |
    Then the work "fv4" of "pennedb" shows its universe:
      | Space opera |
    And adding to the work "fv4" of "pennedb" the universe named "Nowhere land" is refused, no value of the dictionary
    # A character of the dictionary, of no work yet, is a value to pick all the same
    And the "characters" of "pennedb" found by "pilot" are "Pilot" of 0 works

  Scenario: A universe is answered on by its number and taken back, never as a value of any field
    Given the user adds the universe "U1" of "fake"
    And the extension sends the works of "pennedb":
      | work |
      | fv5  |
    When the user answers on the works of "pennedb":
      | work | field    | value       | answer |
      | fv5  | universe | Space opera | typed  |
    Then the work "fv5" of "pennedb" shows among its universe:
      | Space opera | added |
    And answering on the universe of the work "fv5" of "pennedb" as on any field is refused, "Space opera" too
    And answering on the universe of the work "fv5" of "pennedb" by a number of no universe is refused
    When the user answers on the works of "pennedb":
      | work | field    | value       | answer |
      | fv5  | universe | Space opera | no     |
    Then the work "fv5" of "pennedb" shows among its universe:
      | Space opera | crossed out |
    When the user answers on the works of "pennedb":
      | work | field    | value       | answer     |
      | fv5  | universe | Space opera | taken back |
    Then the work "fv5" of "pennedb" shows none of its universe:
      | Space opera |
