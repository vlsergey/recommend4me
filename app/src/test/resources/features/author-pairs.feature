@ci
Feature: The chance two authors are one person
  The authors' duplicates are offered with the chance the two are one person, by the same models as the works'
  duplicates, the grades and interest — a scorer —, the authors giving their own features: their names, the pairs of
  their works said one, the chances of the rest, how many works each wrote, their sites. The model learns of the
  user's words — the authors merged one person, those told apart not — as the authors' duplicates are looked for, its
  chance made of the answers alone, and the offers are ordered by it. Of a content type of their own and its two sites
  ("penned"): the model learns of these words alone.

  Scenario: The model learns of the authors merged and told apart, and orders the offers by its chance
    Given the site "penneda" has the works:
      | work | title        | authors            |
      | ap1  | Ships at sea | ap-mira:Mira Vale  |
      | ap3  | The farm     | ap-tom:Tom Reed    |
      | ap5  | Rain         | ap-lena:Lena Frost |
      | ap7  | Snowfall     | ap-nora:Nora Bell  |
      | ap9  | The mill     | ap-yan:Yan Ross    |
      | ap11 | Lanterns     | ap-ada:Ada Fern    |
      | ap13 | The bridge   | ap-leo:Leo Marsh   |
      | ap15 | Embers       | ap-ivy:Ivy Stone   |
      | ap17 | The quarry   | ap-rex:Rex Dale    |
      | ap19 | The orchard  | ap-ivan:Ivan Gray  |
    And the site "pennedb" has the works:
      | work | title        | authors              |
      | ap2  | Ships at sea | ap-mira-v:Mira Vale  |
      | ap4  | The farm     | ap-olga:Olga Stone   |
      | ap6  | Rain         | ap-lena-f:Lena Frost |
      | ap8  | Snowfall     | ap-nora-b:Nora Bell  |
      | ap10 | The mill     | ap-kim:Kim Hale      |
      | ap12 | Lanterns     | ap-ada-f:Ada Fern    |
      | ap14 | The bridge   | ap-uma:Uma Pike      |
      | ap16 | Embers       | ap-ivy-s:Ivy Stone   |
      | ap18 | The quarry   | ap-sol:Sol Brook     |
      | ap20 | The orchard  | ap-pavel:Pavel Lind  |
    And the user says of the pairs of works of "penned":
      | first           | second          | word |
      | ap1 of penneda  | ap2 of pennedb  | SAME |
      | ap3 of penneda  | ap4 of pennedb  | SAME |
      | ap5 of penneda  | ap6 of pennedb  | SAME |
      | ap7 of penneda  | ap8 of pennedb  | SAME |
      | ap9 of penneda  | ap10 of pennedb | SAME |
      | ap11 of penneda | ap12 of pennedb | SAME |
      | ap13 of penneda | ap14 of pennedb | SAME |
      | ap15 of penneda | ap16 of pennedb | SAME |
      | ap17 of penneda | ap18 of pennedb | SAME |
      | ap19 of penneda | ap20 of pennedb | SAME |
    When the user looks for the duplicates of the authors of "penned"
    Then the offers of two authors of "penned" chosen "all" show:
      | first              | second               | chance |
      | ap-mira of penneda | ap-mira-v of pennedb | told   |
    When the user says of the pairs of authors:
      | first              | second               | word |
      | ap-mira of penneda | ap-mira-v of pennedb | SAME |
      | ap-nora of penneda | ap-nora-b of pennedb | SAME |
      | ap-ada of penneda  | ap-ada-f of pennedb  | SAME |
      | ap-ivy of penneda  | ap-ivy-s of pennedb  | SAME |
    And the user says of the pairs of authors:
      | first             | second             | word      |
      | ap-tom of penneda | ap-olga of pennedb | DIFFERENT |
      | ap-yan of penneda | ap-kim of pennedb  | DIFFERENT |
      | ap-leo of penneda | ap-uma of pennedb  | DIFFERENT |
      | ap-rex of penneda | ap-sol of pennedb  | DIFFERENT |
    And the user looks for the duplicates of the authors of "penned"
    Then the model of the pairs of authors of "penned" shows:
      | fitted               | yes             |
      | learnt of            | DIFFERENT, SAME |
      | plugin               | boosted-trees   |
      | first plugin offered | boosted-trees   |
      | concordance          | measured        |
    # The likelier first: the offers are ordered by their chance
    And the offers of two authors of "penned" chosen "all" show:
      | first              | second               | chance |
      | ap-lena of penneda | ap-lena-f of pennedb | told   |
      | ap-ivan of penneda | ap-pavel of pennedb  | told   |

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
    And the user says of the pairs of works of "penned":
      | first           | second          | word |
      | apc1 of penneda | apc2 of pennedb | SAME |
      | apc3 of penneda | apc4 of pennedb | SAME |
    And the user looks for the duplicates of the authors of "penned"
    And the user says of the pairs of authors:
      | first              | second               | word      |
      | apc-ira of penneda | apc-ira-s of pennedb | SAME      |
      | apc-kai of penneda | apc-ben of pennedb   | DIFFERENT |
    When the user compares the plugins of the authorPairs of "penned"
    Then every plugin of the authorPairs of "penned" is measured on the pairs answered
    When the user looks for the duplicates of the works of "penned"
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
    And the user says of the pairs of works of "penned":
      | first           | second          | word |
      | apm1 of penneda | apm2 of pennedb | SAME |
    When the user looks for the duplicates of the authors of "penned"
    Then the offers of two authors of "penned" chosen "all" show:
      | first              | second               | manners apart |
      | apm-ola of penneda | apm-ola-f of pennedb | told          |

  @ci
  Scenario: The pairs of an author merged into another leave the store at once, a page read anew of the others
    Given the site "penneda" has the works:
      | work | title | authors                |
      | apr1 | Larks | apr-ina:Ina Lark       |
      | apr3 | Wrens | apr-ina:Ina Lark       |
      | apr5 | Ferns | name:Ivo Dale:Ivo Dale |
      | apr7 | Moss  | name:Ivo Dale:Ivo Dale |
    And the site "pennedb" has the works:
      | work | title | authors            |
      | apr2 | Larks | apr-ina-l:Ina Lark |
      | apr4 | Wrens | apr-ola:Ola Wren   |
      | apr6 | Ferns | apr-ivo:Ivo Dale   |
      | apr8 | Moss  | apr-ura:Ura Moss   |
    And the user says of the pairs of works of "penned":
      | first           | second          | word |
      | apr1 of penneda | apr2 of pennedb | SAME |
      | apr3 of penneda | apr4 of pennedb | SAME |
      | apr5 of penneda | apr6 of pennedb | SAME |
      | apr7 of penneda | apr8 of pennedb | SAME |
    When the user looks for the duplicates of the authors of "penned"
    Then the offers of two authors of "penned" chosen "all" show:
      | first                    | second               |
      | apr-ina of penneda       | apr-ina-l of pennedb |
      | apr-ina of penneda       | apr-ola of pennedb   |
      | name:Ivo Dale of penneda | apr-ivo of pennedb   |
      | name:Ivo Dale of penneda | apr-ura of pennedb   |
    # The user's merge: "Ina Lark" of one site is of the other — her pair with "Ola Wren" one author's, not two
    When the user says of the pairs of authors:
      | first              | second               | word |
      | apr-ina of penneda | apr-ina-l of pennedb | SAME |
    # A page of the site gives the author of the name alone a key: merged by the name, as a page is captured
    And the site "penneda" has the works:
      | work | title | authors         |
      | apr9 | Dale  | ivo-77:Ivo Dale |
    # Read anew: no pair of an author merged into another, the pairs of the author merged away gone
    Then the offers of two authors of "penned" chosen "all" show:
      | first              | second             | listed |
      | apr-ina of penneda | apr-ola of pennedb | yes    |
      | ivo-77 of penneda  | apr-ivo of pennedb | no     |
      | ivo-77 of penneda  | apr-ura of pennedb | no     |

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
    And the user says of the pairs of works of "penned":
      | first           | second          | word |
      | asb1 of penneda | asb2 of pennedb | SAME |
      | asb3 of penneda | asb4 of pennedb | SAME |
    When the user looks for the duplicates of the authors of "penned"
    And the user says of the pairs of authors:
      | first              | second             | word      | said by         |
      | asb-max of penneda | asb-oto of pennedb | DIFFERENT | Claude Opus 5.5 |
    Then the offers of two authors of "penned" chosen "all" show:
      | first              | second             | said      | said by         |
      | asb-max of penneda | asb-oto of pennedb | different | Claude Opus 5.5 |
    When the user says of the pairs of authors:
      | first              | second               | word | said by         |
      | asb-eva of penneda | asb-eva-d of pennedb | SAME | Claude Opus 5.5 |
    Then the author "asb-eva" of "penneda" shows:
      | accounts                       | asb-eva of penneda, asb-eva-d of pennedb |
      | asb-eva of penneda merged by   | nothing                                  |
      | asb-eva-d of pennedb merged by | the model Claude Opus 5.5                |
    When the user says of the pairs of authors:
      | first              | second             | word      |
      | asb-max of penneda | asb-oto of pennedb | DIFFERENT |
    Then the offers of two authors of "penned" chosen "all" show:
      | first              | second             | said      | said by  |
      | asb-max of penneda | asb-oto of pennedb | different | the user |
