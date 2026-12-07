Feature: A site's tags described by the site
  A site's tag not described yet is asked of the browser — the one queue of the pages the application wants of the
  site, every tag of it in it — and described by what the site answers. Of a site of its own ("descsite"): a page sent
  hands the browser the oldest few requests of its site, and those the other scenarios' tags left on a shared one would
  be older.

  Scenario: A site's tag not described yet is asked of the browser once, and what the site answers describes it
    When the site "descsite" has the works:
      | work | tags         |
      | td1  | wrecks,hulks |
    Then the tag "wrecks" of "descsite" shows:
      | awaits a description of | descsite |
    And the tag "hulks" of "descsite" shows:
      | awaits a description of | descsite |
    When the site "descsite" has the works:
      | work | tags   |
      | td2  | wrecks |
    # In this order, the first by its form
    Then the browser was asked the descriptions of the tags of "descsite": "wrecks, hulks"
    When the extension sends the page "https://descsite.example/tags/wrecks": "Ships broken apart"
    And the extension sends the page "https://descsite.example/tags/hulks": ""
    Then the tag "wrecks" of "descsite" shows:
      | descriptions            | descsite: Ships broken apart |
      | awaits a description of | none                         |
    And the tag "hulks" of "descsite" shows:
      | awaits a description of | none |
    When the site "descsite" has the works:
      | work | tags         |
      | td3  | wrecks,hulks |
    Then the browser was asked the descriptions of the tags of "descsite": "none"
