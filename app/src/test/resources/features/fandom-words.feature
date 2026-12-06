Feature: What a site says of its fandoms between them
  A fandom's own page on the site tells its synonyms and the fandoms above it: a synonym of a fandom is of its universe
  — the synonym's universe of it alone merged into the fandom's —, a fandom under another has its universe under the
  other's; what is told before a work has the fandom done as one has it; a page read again undoing nothing the user
  said.

  Scenario: A fandom's synonyms are of its universe, a fandom under another has its universe under the other's
    Given the extension sends the work "sfw1" of "site" of the fandom "sfw-mdzs" named "Modao Zushi"
    And the extension sends the work "sfw2" of "site" of the fandom "sfw-syn" named "Mo Dao Zu Shi"
    And the extension sends the work "sfw3" of "site" of the fandom "sfw-all" named "Modao Zushi & Related"
    And the extension sends the work "sfw4" of "site" of the fandom "sfw-cartoon" named "Modao Zushi (Cartoon)"
    Then the site's fandoms "sfw-mdzs" and "sfw-syn" of "site" are of two universes, noted
    When the site "site" sends the page of its fandom "sfw-mdzs": its synonyms "sfw-syn, sfw-late", above it "sfw-all"
    Then the site's fandom "sfw-syn" of "site" is of the universe of its "sfw-mdzs"
    And the universe noted of the site's fandom "sfw-syn" is gone
    And the universe of the site's fandom "sfw-mdzs" of "site" is under the universe of its "sfw-all" alone
    When the site "site" sends the page of its fandom "sfw-cartoon": its synonyms "", above it "sfw-all"
    Then the universe of the site's fandom "sfw-cartoon" of "site" is under the universe of its "sfw-all" alone

  Scenario: What a fandom's page told before a work had the fandom is done as one has it
    Given the extension sends the work "sfw7" of "site" of the fandom "sfw-gk" named "Guardian"
    And the extension sends the work "sfw8" of "site" of the fandom "sfw-gk-all" named "Guardian & Related"
    And the site "site" sends the page of its fandom "sfw-gk": its synonyms "sfw-gk-late", above it ""
    When the site "site" sends the page of its fandom "sfw-gk-drama": its synonyms "", above it "sfw-gk-all"
    And the extension sends the work "sfw5" of "site" of the fandom "sfw-gk-late" named "Zhen Hun"
    Then the site's fandom "sfw-gk-late" of "site" is of the universe of its "sfw-gk"
    When the extension sends the work "sfw6" of "site" of the fandom "sfw-gk-drama" named "Guardian (Drama)"
    Then the universe of the site's fandom "sfw-gk-drama" of "site" is under the universe of its "sfw-gk-all" alone

  Scenario: A fandom's page read again undoes nothing the user said of its synonyms and the fandoms above it
    Given the extension sends the work "sfw9" of "site" of the fandom "sfw-tgcf" named "Tian Guan Ci Fu"
    And the extension sends the work "sfw10" of "site" of the fandom "sfw-tgcf-syn" named "Heaven Official's Blessing"
    And the extension sends the work "sfw11" of "site" of the fandom "sfw-tgcf-all" named "TGCF & Related"
    And the site "site" sends the page of its fandom "sfw-tgcf": its synonyms "sfw-tgcf-syn", above it "sfw-tgcf-all"
    When the user takes the site's fandom "sfw-tgcf-syn" of "site" out of its universe
    And the user takes the universe of the site's fandom "sfw-tgcf" of "site" from under the universe of its "sfw-tgcf-all"
    And the site "site" sends the page of its fandom "sfw-tgcf": its synonyms "sfw-tgcf-syn", above it "sfw-tgcf-all"
    Then the site's fandom "sfw-tgcf-syn" of "site" is of the universe noted of it
    And the universe of the site's fandom "sfw-tgcf" of "site" is under no universe
