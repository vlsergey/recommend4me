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
    Given the site "penneda" has the works:
      | work | title | authors          |
      | apc1 | Snow  | apc-ira:Ira Snow |
    And the site "pennedb" has the works:
      | work | title | authors            |
      | apc2 | Snow  | apc-ira-s:Ira Snow |
    And the site "penneda" has the works:
      | work | title | authors          |
      | apc3 | Sand  | apc-kai:Kai Dune |
    And the site "pennedb" has the works:
      | work | title | authors          |
      | apc4 | Sand  | apc-ben:Ben Moss |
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

  Scenario: Two authors writing in one language are offered with how far their manners are apart
    Given the site "penneda" has the works:
      | work | title | authors         |
      | apm1 | Fog   | apm-ola:Ola Fog |
    And the user answers on the works of "penneda":
      | work | field     | value | answer |
      | apm1 | languages | ru    | yes    |
    And the work "apm1" of "penneda" has the chapters:
      """
      Она шла словно во сне, и вдруг остановилась. Потом она снова пошла, и снова остановилась.
      """
    And the site "pennedb" has the works:
      | work | title | authors           |
      | apm2 | Fog   | apm-ola-f:Ola Fog |
    And the user answers on the works of "pennedb":
      | work | field     | value | answer |
      | apm2 | languages | ru    | yes    |
    And the work "apm2" of "pennedb" has the chapters:
      """
      Она смотрела словно сквозь него и молчала. Потом она снова улыбнулась, и он понял.
      """
    And the user says the work "apm1" of "penneda" and the work "apm2" of "pennedb" of "penned" are one work
    When the user looks for the authors' duplicates of "penned"
    Then the authors "apm-ola" of "penneda" and "apm-ola-f" of "pennedb" of "penned" are offered with how far their manners are apart

  @ci
  Scenario: The pairs of an author merged into another leave the store at once, a page read anew of the others
    Given works of the two sites said one work of "penned", by their authors:
      | apr1 | Larks  | apr-ina       | Ina Lark | apr2 | apr-ina-l | Ina Lark |
      | apr3 | Wrens  | apr-ina       | Ina Lark | apr4 | apr-ola   | Ola Wren |
      | apr5 | Ferns  | name:Ivo Dale | Ivo Dale | apr6 | apr-ivo   | Ivo Dale |
      | apr7 | Moss   | name:Ivo Dale | Ivo Dale | apr8 | apr-ura   | Ura Moss |
    When the user looks for the authors' duplicates of "penned"
    And the user reads the offers of "penned"
    # The user's merge: "Ina Lark" of one site is of the other — her pair with "Ola Wren" one author's, not two
    And the user says the authors "apr-ina" of "penneda" and "apr-ina-l" of "pennedb" are one-person
    # A page of the site gives the author of the name alone a key: merged by the name, as a page is captured
    And the site "penneda" has the works:
      | work | title | authors         |
      | apr9 | Dale  | ivo-77:Ivo Dale |
    Then the offers of "penned" read anew hold no pair of an author merged into another, 3 of those read before gone

  Scenario: A word on two authors a model said is shown so, the user's own is not
    A word on two authors said by a model the user had mark them, not by the user's own hand, is kept with the word and
    shown so, by the model's name, as the words on the works' pairs are (owner, 2026-12-06: "yes, add the mark for the
    authors"). The user's own word said after it has no such name.
    Given the site "penneda" has the works:
      | work | title | authors          |
      | asb1 | Dunes | asb-eva:Eva Dune |
    And the site "pennedb" has the works:
      | work | title | authors            |
      | asb2 | Dunes | asb-eva-d:Eva Dune |
    And the site "penneda" has the works:
      | work | title | authors          |
      | asb3 | Reefs | asb-max:Max Reef |
    And the site "pennedb" has the works:
      | work | title | authors         |
      | asb4 | Reefs | asb-oto:Oto Kai |
    And the user says the work "asb1" of "penneda" and the work "asb2" of "pennedb" of "penned" are one work
    And the user says the work "asb3" of "penneda" and the work "asb4" of "pennedb" of "penned" are one work
    When the user looks for the authors' duplicates of "penned"
    And the model "Claude Opus 5.5" says the authors "asb-max" of "penneda" and "asb-oto" of "pennedb" are different
    Then the offer of the authors "asb-max" of "penneda" and "asb-oto" of "pennedb" of "penned" tells it was said by "Claude Opus 5.5"
    When the model "Claude Opus 5.5" says the authors "asb-eva" of "penneda" and "asb-eva-d" of "pennedb" are one-person
    Then the authors "asb-eva" of "penneda" and "asb-eva-d" of "pennedb" of "penned" are one, merged by "Claude Opus 5.5"
    When the user says the authors "asb-max" of "penneda" and "asb-oto" of "pennedb" are different
    Then the offer of the authors "asb-max" of "penneda" and "asb-oto" of "pennedb" of "penned" tells it was said by the user
