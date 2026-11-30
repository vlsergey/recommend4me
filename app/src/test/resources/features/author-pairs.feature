# A minute of the scenarios together, of the models learnt and the authors' searches: in CI alone
@ci
Feature: The chance two authors are one person
  The authors' duplicates are offered with the chance the two are one person, by the same models as the works'
  duplicates, the grades and interest — a scorer —, the authors giving their own features: their names, the pairs of
  their works said one, the chances of the rest, how many works each wrote, their sites. The model learns of the
  user's words — the authors merged one person, those told apart not — as the authors' duplicates are looked for, its
  chance made of the answers alone, and the offers are ordered by it. Of a content type of their own and its two sites
  ("penned"): the model learns of these words alone.

  Scenario: The model learns of the authors merged and told apart, and orders the offers by its chance
    Given works of the two sites said one work of "penned", by their authors:
      | ap1  | Ships at sea | ap-mira  | Mira Vale   | ap2  | ap-mira-v  | Mira Vale   |
      | ap3  | The farm     | ap-tom   | Tom Reed    | ap4  | ap-olga    | Olga Stone  |
      | ap5  | Rain         | ap-lena  | Lena Frost  | ap6  | ap-lena-f  | Lena Frost  |
      | ap7  | Snowfall     | ap-nora  | Nora Bell   | ap8  | ap-nora-b  | Nora Bell   |
      | ap9  | The mill     | ap-yan   | Yan Ross    | ap10 | ap-kim     | Kim Hale    |
      | ap11 | Lanterns     | ap-ada   | Ada Fern    | ap12 | ap-ada-f   | Ada Fern    |
      | ap13 | The bridge   | ap-leo   | Leo Marsh   | ap14 | ap-uma     | Uma Pike    |
      | ap15 | Embers       | ap-ivy   | Ivy Stone   | ap16 | ap-ivy-s   | Ivy Stone   |
      | ap17 | The quarry   | ap-rex   | Rex Dale    | ap18 | ap-sol     | Sol Brook   |
      | ap19 | The orchard  | ap-ivan  | Ivan Gray   | ap20 | ap-pavel   | Pavel Lind  |
    When the user looks for the authors' duplicates of "penned"
    Then the authors "ap-mira" of "penneda" and "ap-mira-v" of "pennedb" of "penned" are offered with a chance
    When the user says the authors of the two sites are one-person:
      | ap-mira | ap-mira-v |
      | ap-nora | ap-nora-b |
      | ap-ada  | ap-ada-f  |
      | ap-ivy  | ap-ivy-s  |
    And the user says the authors of the two sites are different:
      | ap-tom | ap-olga |
      | ap-yan | ap-kim  |
      | ap-leo | ap-uma  |
      | ap-rex | ap-sol  |
    And the user looks for the authors' duplicates of "penned"
    Then the model of the authors' pairs of "penned" learnt of authors merged and authors told apart
    And the offers of the authors of "penned" are ordered by their chance
    And the authors "ap-lena" of "penneda" and "ap-lena-f" of "pennedb" of "penned" are likelier one person than "ap-ivan" of "penneda" and "ap-pavel" of "pennedb"

  Scenario: The scorers are compared on both searches, each measured on the pairs answered
    Given the site "penneda" has the work "apc1" titled "Snow" by the author "apc-ira" named "Ira Snow"
    And the site "pennedb" has the work "apc2" titled "Snow" by the author "apc-ira-s" named "Ira Snow"
    And the site "penneda" has the work "apc3" titled "Sand" by the author "apc-kai" named "Kai Dune"
    And the site "pennedb" has the work "apc4" titled "Sand" by the author "apc-ben" named "Ben Moss"
    And the user says the work "apc1" of "penneda" and the work "apc2" of "pennedb" of "penned" are one work
    And the user says the work "apc3" of "penneda" and the work "apc4" of "pennedb" of "penned" are one work
    And the user looks for the authors' duplicates of "penned"
    And the user says the authors "apc-ira" of "penneda" and "apc-ira-s" of "pennedb" are one-person
    And the user says the authors "apc-kai" of "penneda" and "apc-ben" of "pennedb" are different
    When the user compares the plugins of the authorPairs of "penned"
    Then every plugin of the authorPairs of "penned" is measured on the pairs answered
    When the user looks for the works' duplicates of "penned"
    And the user compares the plugins of the pairs of "penned"
    Then every plugin of the pairs of "penned" is measured on the pairs answered

  Scenario: An account of a site no page named is the account its likely author was given by the name alone there
    Given authors of the two sites the user merged, of works said one work of "penned":
      | apm1 | Tale 0 | apm-a0 | Ada Moss | apm2 | apm-b0 | Ada Moss |
      | apm3 | Tale 1 | apm-a1 | Bea Lund | apm4 | apm-b1 | Bea Lund |
      | apm5 | Tale 2 | apm-a2 | Cyd Rowe | apm6 | apm-b2 | Cyd Rowe |
      | apm7 | Tale 3 | apm-a3 | Dot Hale | apm8 | apm-b3 | Dot Hale |
      | apm9 | Tale 4 | apm-a4 | Eli Ford | apm10 | apm-b4 | Eli Ford |
      | apm11 | Tale 5 | apm-a5 | Fay Nash | apm12 | apm-b5 | Fay Nash |
      | apm13 | Tale 6 | apm-a6 | Gus Tate | apm14 | apm-b6 | Gus Tate |
      | apm15 | Tale 7 | apm-a7 | Hal Pike | apm16 | apm-b7 | Hal Pike |
      | apm17 | Tale 8 | apm-a8 | Ike Snow | apm18 | apm-b8 | Ike Snow |
      | apm19 | Tale 9 | apm-a9 | Jo Vane | apm20 | apm-b9 | Jo Vane |
      | apm21 | Tale 10 | apm-a10 | Kit Lowe | apm22 | apm-b10 | Kit Lowe |
      | apm23 | Tale 11 | apm-a11 | Lu Penn | apm24 | apm-b11 | Lu Penn |
      | apm25 | Tale 12 | apm-a12 | Max Dorn | apm26 | apm-b12 | Max Dorn |
      | apm27 | Tale 13 | apm-a13 | Ned Cole | apm28 | apm-b13 | Ned Cole |
      | apm29 | Tale 14 | apm-a14 | Oda Rook | apm30 | apm-b14 | Oda Rook |
      | apm31 | Tale 15 | apm-a15 | Pia Vail | apm32 | apm-b15 | Pia Vail |
    And works of the two sites said one work of "penned", by their authors:
      | ap21 | Moonrise | name:Eve Hart | Eve Hart | ap22 | ap-eve-h | Eve Hart |
      | ap23 | Moonset  | name:Eve Hart | Eve Hart | ap24 | ap-eve-h | Eve Hart |
    And the author "ap-eve-h" of "pennedb" lists the account "70707" of "penneda", of no name
    When the user looks for the authors' duplicates of "penned"
    Then the works "ap21" and "ap23" of "penneda" are by the account "70707" named "Eve Hart", one person with "ap-eve-h" of "pennedb"
