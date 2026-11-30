Feature: The chance two authors are one person
  The authors' duplicates are offered with the chance the two are one person, by the same plugin of pairs as the
  works' duplicates, the authors giving their own features: their names, the pairs of their works said one, the
  chances of the rest, how many works each wrote, their sites. The model learns of the user's words — the authors
  merged one person, those told apart not — as the authors' duplicates are looked for, and the offers are ordered by
  its chance. Of a content type of their own and its two sites ("penned"): the model learns of these words alone.

  Scenario: The model learns of the authors merged and told apart, and orders the offers by its chance
    Given the site "penneda" has the work "ap1" titled "Ships at sea" by the author "ap-mira" named "Mira Vale"
    And the site "pennedb" has the work "ap2" titled "Ships at sea" by the author "ap-mira-v" named "Mira Vale"
    And the site "penneda" has the work "ap3" titled "The farm" by the author "ap-tom" named "Tom Reed"
    And the site "pennedb" has the work "ap4" titled "The farm" by the author "ap-olga" named "Olga Stone"
    And the site "penneda" has the work "ap5" titled "Rain" by the author "ap-lena" named "Lena Frost"
    And the site "pennedb" has the work "ap6" titled "Rain" by the author "ap-lena-f" named "Lena Frost"
    And the user says the work "ap1" of "penneda" and the work "ap2" of "pennedb" of "penned" are one work
    And the user says the work "ap3" of "penneda" and the work "ap4" of "pennedb" of "penned" are one work
    And the user says the work "ap5" of "penneda" and the work "ap6" of "pennedb" of "penned" are one work
    When the user looks for the authors' duplicates of "penned"
    Then the authors "ap-mira" of "penneda" and "ap-mira-v" of "pennedb" of "penned" are offered with a chance
    When the user says the authors "ap-mira" of "penneda" and "ap-mira-v" of "pennedb" are one-person
    And the user says the authors "ap-tom" of "penneda" and "ap-olga" of "pennedb" are different
    And the user looks for the authors' duplicates of "penned"
    Then the model of the authors' pairs of "penned" learnt of authors merged and authors told apart
    And the offers of the authors of "penned" are ordered by their chance
    And the authors "ap-lena" of "penneda" and "ap-lena-f" of "pennedb" of "penned" are likelier one person than "ap-tom" of "penneda" and "ap-olga" of "pennedb"

  Scenario: The plugins of pairs are compared on both searches, each measured on the pairs answered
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
