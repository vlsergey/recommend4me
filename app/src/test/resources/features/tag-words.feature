Feature: What a site says of its tags between them
  A tag's own page on the site tells its synonyms and the tags right above and under it, done in the queue: a synonym of
  a tag is of its normalized tag — the synonym's own tag of it alone merged into that one —, a tag right above or under
  another has its normalized tag above or under the other's; what is told before a work has the tag done as one has it;
  a page read again undoing nothing the user said.

  Scenario: A site's synonyms of a tag are of its tag, a tag right above or under another has its tag so
    Given the extension sends the page of the work "stw1" of "site" of the tags "stw-angst"
    And the extension sends the page of the work "stw2" of "site" of the tags "stw-angsty"
    And the extension sends the page of the work "stw3" of "site" of the tags "stw-emotions"
    And the extension sends the page of the work "stw4" of "site" of the tags "stw-hc"
    Then the site's tags "stw-angst" and "stw-angsty" of "site" are of two tags, noted
    When the site "site" sends the page of its tag "stw-angst": its synonyms "stw-angsty, stw-late", above it "stw-emotions", under it "stw-hc"
    And the background has run
    Then the site's tag "stw-angsty" of "site" is of the tag of its "stw-angst"
    And the tag noted of the site's "stw-angsty" is gone
    And the tag of the site's "stw-angst" of "site" is right under the tag of its "stw-emotions" alone
    And the tag of the site's "stw-hc" of "site" is right under the tag of its "stw-angst" alone
    And the site's tag "stw-late" of "site" is of the tag of its "stw-angst"

  Scenario: A tag told under another before a work has it is put under it once one has it
    Given the extension sends the page of the work "stw6" of "site" of the tags "stw-grief"
    When the site "site" sends the page of its tag "stw-deep": its synonyms "", above it "stw-grief", under it ""
    And the extension sends the page of the work "stw5" of "site" of the tags "stw-deep"
    Then the tag of the site's "stw-deep" of "site" is right under the tag of its "stw-grief" alone

  Scenario: A tag's page read again undoes nothing the user said of its synonyms and the tags above it
    Given the extension sends the page of the work "stw7" of "site" of the tags "stw-fluff"
    And the extension sends the page of the work "stw8" of "site" of the tags "stw-fluffy"
    And the extension sends the page of the work "stw9" of "site" of the tags "stw-mood"
    And the site "site" sends the page of its tag "stw-fluff": its synonyms "stw-fluffy", above it "stw-mood", under it ""
    And the background has run
    When the user takes the site's tag "stw-fluffy" of "site" out of its tag
    And the user takes the tag of the site's "stw-fluff" of "site" from under the tag of its "stw-mood"
    And the site "site" sends the page of its tag "stw-fluff": its synonyms "stw-fluffy", above it "stw-mood", under it ""
    And the background has run
    Then the site's tag "stw-fluffy" of "site" is of the tag noted of it
    And the tag of the site's "stw-fluff" of "site" is under no tag
