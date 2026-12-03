Feature: The pairings a work may have
  Every pair of a work's main characters is a pairing it may have, the original characters pairing with anyone. The
  model of the pairings learns of the works the user answered on their pairings, of the pairs of their characters; a
  pair of another work's own it was not made of — of a character none of them had — is scored all the same, by the
  names and the sexes of its two characters, and offered with its chance. Of the content type of two sites ("penned").

  Scenario: A pair of a character no work the model learnt of had is offered with the model's chance
    Given the extension sends a page of the work "pb1" of "penneda"
    And the extension sends a page of the work "pb2" of "penneda"
    When the user adds to the work "pb1" of "penneda" the "characters" named "Conseil"
    And the user adds to the work "pb1" of "penneda" the "pairings" "pair:conseil|oc:male"
    And the background has run
    And the user adds to the work "pb2" of "penneda" the "characters" named "Pierre Aronnax"
    And the background has run
    Then the work "pb2" of "penneda" is offered the pairing "pair:oc:female|pierre aronnax" with the model's chance
