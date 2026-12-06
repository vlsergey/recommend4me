Feature: An AdultFanFiction work read anew
  A work of AdultFanFiction known by its card is read anew on the user's press: its first chapter's page, which names
  every chapter, then every other chapter's page. The site asked a request at a time, the pause the source's settings
  say apart.

  Background:
    Given the setting "requestDelayMs" of the site "aff" is "0"
    And the extension sends the page "https://hp.adult-fanfiction.org/" saved as "source-aff/pages/list.html"
    And the site answers "https://hp.adult-fanfiction.org/story.php?no=600100589" with the page saved as "source-aff/pages/story.html"
    And the site answers "https://hp.adult-fanfiction.org/story.php?no=600100589&chapter=2" with the page saved as "source-aff/pages/chapter.html"

  Scenario: A work known by its card read anew gives every chapter, the text of each the site gave
    When the user asks for the work "hp-600100589" of "aff" anew
    Then the work "hp-600100589" of "aff" shows:
      | chapters      | 5           |
      | first chapter | Unimportant |
    And the work "hp-600100589" of "aff" has the text of its chapter "2"
    And the work "hp-600100589" of "aff" has no text of its chapter "3"
