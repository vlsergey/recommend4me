Feature: What a site says of its fandoms between them
  A fandom's own page on the site tells its synonyms and the fandoms above it: a synonym of a fandom is of its universe
  — the synonym's universe of it alone merged into the fandom's —, a fandom under another has its universe under the
  other's; what is told before a work has the fandom done as one has it; a page read again undoing nothing the user
  said.

  Scenario: A fandom's synonyms are of its universe, a fandom under another has its universe under the other's
    Given the extension sends the works of "site":
      | work | fandoms                           |
      | sfw1 | sfw-mdzs:Modao Zushi              |
      | sfw2 | sfw-syn:Mo Dao Zu Shi             |
      | sfw3 | sfw-all:Modao Zushi & Related     |
      | sfw4 | sfw-cartoon:Modao Zushi (Cartoon) |
    Then the fandoms of "site" are of the universes:
      | fandom   | universe |
      | sfw-mdzs | Modao    |
      | sfw-syn  | Synonym  |
    When the site "site" tells of its fandoms:
      | fandom      | synonyms          | above   |
      | sfw-mdzs    | sfw-syn, sfw-late | sfw-all |
      | sfw-cartoon |                   | sfw-all |
    Then the fandoms of "site" are of the universes:
      | fandom   | universe |
      | sfw-mdzs | Modao    |
      | sfw-syn  | Modao    |
    And the universe "Synonym" shows:
      | fact   | value |
      | listed | no    |
    And the universe "fandom sfw-mdzs of site" shows:
      | fact  | value                  |
      | under | fandom sfw-all of site |
    And the universe "fandom sfw-cartoon of site" shows:
      | fact  | value                  |
      | under | fandom sfw-all of site |

  Scenario: What a fandom's page told before a work had the fandom is done as one has it
    Given the extension sends the works of "site":
      | work | fandoms                       |
      | sfw7 | sfw-gk:Guardian               |
      | sfw8 | sfw-gk-all:Guardian & Related |
    And the site "site" tells of its fandoms:
      | fandom       | synonyms    | above      |
      | sfw-gk       | sfw-gk-late |            |
      | sfw-gk-drama |             | sfw-gk-all |
    When the extension sends the works of "site":
      | work | fandoms                       |
      | sfw5 | sfw-gk-late:Zhen Hun          |
      | sfw6 | sfw-gk-drama:Guardian (Drama) |
    Then the fandoms of "site" are of the universes:
      | fandom      | universe |
      | sfw-gk      | Guardian |
      | sfw-gk-late | Guardian |
    And the universe "fandom sfw-gk-drama of site" shows:
      | fact  | value                     |
      | under | fandom sfw-gk-all of site |

  Scenario: A fandom's page read again undoes nothing the user said of its synonyms and the fandoms above it
    Given the extension sends the works of "site":
      | work  | fandoms                                 |
      | sfw9  | sfw-tgcf:Tian Guan Ci Fu                |
      | sfw10 | sfw-tgcf-syn:Heaven Official's Blessing |
      | sfw11 | sfw-tgcf-all:TGCF & Related             |
    And the site "site" tells of its fandoms:
      | fandom   | synonyms     | above        |
      | sfw-tgcf | sfw-tgcf-syn | sfw-tgcf-all |
    When the user moves the fandoms of "site":
      | fandom       | to                    |
      | sfw-tgcf-syn | a universe of its own |
    And the user relates the universes:
      | universe                | relation  | other                       |
      | fandom sfw-tgcf of site | not under | fandom sfw-tgcf-all of site |
    Then the fandoms of "site" are of the universes:
      | fandom       | universe |
      | sfw-tgcf     | Tgcf     |
      | sfw-tgcf-syn | Synonym  |
    When the site "site" tells of its fandoms:
      | fandom   | synonyms     | above        |
      | sfw-tgcf | sfw-tgcf-syn | sfw-tgcf-all |
    Then the fandoms of "site" are of the universes:
      | fandom       | universe |
      | sfw-tgcf     | Tgcf     |
      | sfw-tgcf-syn | Synonym  |
    And the universe "fandom sfw-tgcf of site" shows:
      | fact  | value |
      | under | none  |
