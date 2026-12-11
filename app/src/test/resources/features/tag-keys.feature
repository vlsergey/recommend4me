@ci
Feature: The values of a work's tags are the tags of the dictionary alone
  A work's tags are normative tags, named by their numbers: never a word, never a site's own key of its tag. A tag is
  answered on and taken back by its number, or found or made by a name; the answer on a field of any value refuses the
  tags. An answer by a key no tag has is refused, by the tag's number and by the marking alike — a model learnt of it
  would offer it to every work —, and a tag merged into another since the tags' model was fitted is neither shown nor offered till the model is
  fitted again (2026-12-10: the works of fanfics.me were offered the tags 275 and 646 at 0.9, merged away the night
  before). Of a site of its own ("tagkeys"), its tags' model learnt of its own works alone.

  Scenario: An answer on the tags by a key that is no tag is refused, nothing said of the work
    Given the site "tagkeys" has the works:
      | work | title       | tags  |
      | tk1  | Tide tables | tides |
    Then answering on the tags of the work "tk1" of "tagkeys" by the key "хогвартс" is refused: no such tag
    And answering on the tags of the work "tk1" of "tagkeys" by the key "tides" is refused: no such tag
    And answering on the tags of the work "tk1" of "tagkeys" by the key "999999999" is refused: no such tag
    And answering on the tags of the work "tk1" of "tagkeys" as on any field is refused, the tag "tides" too
    And the user said nothing of the "tags" of the work "tk1" of "tagkeys"
    And every tag the work "tk1" of "tagkeys" is shown or offered is a tag of the dictionary

  Scenario: A tag merged into another since the tags' model was fitted is neither shown nor offered
    Given the extension sends the works of "tagkeys":
      | work | title    | tags | annotation                  |
      | tk2  | Kelp one | kelp | Kelp forests under the sea  |
      | tk3  | Kelp two | kelp | Kelp forests by the shore   |
      | tk4  | Weed one | weed | Seaweed on the rocks        |
      | tk5  | Open sea |      | The open sea far from shore |
    And the user answers on the works of "tagkeys":
      | work | field | value | answer |
      | tk2  | tags  | kelp  | yes    |
      | tk3  | tags  | kelp  | yes    |
      | tk4  | tags  | weed  | yes    |
      | tk4  | tags  | kelp  | no     |
    And the background has run
    Then the work "tk5" of "tagkeys" is offered its tags:
      | kelp | some |
    And every tag the work "tk5" of "tagkeys" is shown or offered is a tag of the dictionary
    # The model kept names the tag merged away till it is fitted again
    When the user merges the tag of the site's "kelp" of "tagkeys" into that of its "weed" of "tagkeys"
    Then every tag the work "tk5" of "tagkeys" is shown or offered is a tag of the dictionary
    And every tag the work "tk2" of "tagkeys" is shown or offered is a tag of the dictionary

  Scenario: A tag answered on by its number and taken back, a tag typed by a name made
    Given the site "tagkeys" has the works:
      | work | title       | tags  |
      | tk6  | Lagoon charts | lagoons |
    When the user answers on the works of "tagkeys":
      | work | field | value      | answer |
      | tk6  | tags  | lagoons    | no     |
      | tk6  | tags  | atoll bays | typed  |
    Then the user's words on the tags of the work "tk6" of "tagkeys" are:
      | lagoons          | no  |
      | named atoll bays | yes |
    And every tag the work "tk6" of "tagkeys" is shown or offered is a tag of the dictionary
    When the user answers on the works of "tagkeys":
      | work | field | value | answer     |
      | tk6  | tags  | lagoons | taken back |
    Then the user's words on the tags of the work "tk6" of "tagkeys" are:
      | named atoll bays | yes |
