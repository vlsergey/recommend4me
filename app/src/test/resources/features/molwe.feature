Feature: A Molwe work read anew
  A work of Molwe is read anew on the user's press: its page as a work of fan fiction, which the site sends on to its
  own page of an original work, then every chapter it names. The site asked a request at a time, the pause the source's
  settings say apart.

  Background:
    Given the setting "requestDelayMs" of the site "molwe" is "0"
    And the site sends "https://molwe.ru/fanfics/20656" on to "https://molwe.ru/originals/20656"
    And the site answers "https://molwe.ru/originals/20656" with the page saved as "source-molwe/pages/original.html"

  Scenario: An original work known by its author's page read anew is read of the page the site sent it on to
    Given the extension sends the page "https://molwe.ru/author/34129" saved as "source-molwe/pages/author.html"
    When the user asks for the work "20656" of "molwe" anew
    Then the work "20656" of "molwe" shows:
      | reviews         | 1        |
      | review 29162 by | Reader 1 |
