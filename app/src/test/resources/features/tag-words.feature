@ci
Feature: What a site says of its tags between them
  A tag's own page on the site tells its synonyms and the tags right above and under it, done in the queue: a synonym of
  a tag is of its normalized tag — the synonym's own tag of it alone merged into that one —, a tag right above or under
  another has its normalized tag above or under the other's; what is told before a work has the tag done as one has it;
  a page read again undoing nothing the user said.

  Scenario: A site's synonyms of a tag are of its tag, a tag right above or under another has its tag so
    Given the site "site" has the works:
      | work | tags         |
      | stw1 | stw-angst    |
      | stw2 | stw-angsty   |
      | stw3 | stw-emotions |
      | stw4 | stw-hc       |
    Then the tag "stw-angst" of "site" shows:
      | site's tags | site:stw-angst |
    And the tag "stw-angsty" of "site" shows:
      | site's tags | site:stw-angsty |
    When the user opens the screen of the tag "stw-angsty" of "site"
    And the site "site" sends the page of its tag "stw-angst": its synonyms "stw-angsty, stw-late", above it "stw-emotions", under it "stw-hc"
    And the background has run
    Then the tag "stw-angst" of "site" shows:
      | site's tags | site:stw-angst, site:stw-angsty, site:stw-late |
      | above       | Stw-emotions                                   |
    And the screen of the tag opened says there is no such tag
    And the tag "stw-hc" of "site" shows:
      | above | Stw-angst |

  Scenario: Refused site synonyms and parents leave the other relations in the portion intact
    Given the extension sends the works of "tagverse":
      | work   | title      | tags                                             | annotation    | fandoms         |
      | stwref | The island | stwisland,stwshore,stwbeach,stwcloud,stwlandform | A quiet shore | stwreef:Stwreef |
    When the background has run
    And the user sorts the tags of "tagverse":
      | tag       | universe                   |
      | stwisland | fandom stwreef of tagverse |
    And the user says on the screens of the tags of "tagverse":
      | tag         | says     | what     |
      | stwshore    | is named | Shore    |
      | stwlandform | is named | Landform |
      | stwbeach    | is under | stwshore |
    # Merging shore into island would put a general tag under a universe tag.
    # The same constraint refuses cloud as a child, but landform is a valid parent.
    When the site "tagverse" sends the page of its tag "stwisland": its synonyms "stwshore", above it "stwlandform", under it "stwcloud"
    And the background has run
    Then the tag "stwshore" of "tagverse" shows:
      | site's tags | tagverse:stwshore |
    And the tag "stwbeach" of "tagverse" shows:
      | above | Shore |
    And the tag "stwcloud" of "tagverse" shows:
      | above | none |
    And the tag "stwisland" of "tagverse" shows:
      | above | Landform |

  Scenario: A tag told under another before a work has it is put under it once one has it
    Given the site "site" has the works:
      | work | tags      |
      | stw6 | stw-grief |
    When the site "site" sends the page of its tag "stw-deep": its synonyms "", above it "stw-grief", under it ""
    And the site "site" has the works:
      | work | tags     |
      | stw5 | stw-deep |
    Then the tag "stw-deep" of "site" shows:
      | above | Stw-grief |

  Scenario: A tag's page read again undoes nothing the user said of its synonyms and the tags above it
    Given the site "site" has the works:
      | work | tags       |
      | stw7 | stw-fluff  |
      | stw8 | stw-fluffy |
      | stw9 | stw-mood   |
    And the site "site" sends the page of its tag "stw-fluff": its synonyms "stw-fluffy", above it "stw-mood", under it ""
    And the background has run
    When the user says on the screens of the tags of "site":
      | tag        | says                             | what      |
      | stw-fluffy | is taken out to a tag of its own |           |
      | stw-mood   | is unrelated to                  | stw-fluff |
    And the site "site" sends the page of its tag "stw-fluff": its synonyms "stw-fluffy", above it "stw-mood", under it ""
    And the background has run
    Then the tag "stw-fluffy" of "site" shows:
      | site's tags | site:stw-fluffy |
    And the tag "stw-fluff" of "site" shows:
      | site's tags | site:stw-fluff |
      | above       | none           |
