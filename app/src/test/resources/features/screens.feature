Feature: The screens of the interface are addresses of their own
  A screen is a link, opened in a tab of its own and kept in the history: every address of a screen is the same page of
  the interface, which shows the screen its address names. The works of a content type are at its id — of a type there
  is; an address of no type is no page.

  Scenario: The address of a screen, of a type's works and of its works of a universe opens the interface
    When the browser opens the address "/universes"
    Then the page of the interface is shown
    When the browser opens the address "/tags/books"
    Then the page of the interface is shown
    When the browser opens the address "/penned"
    Then the page of the interface is shown
    When the browser opens the address "/penned/universe/7"
    Then the page of the interface is shown

  Scenario: The address of a type there is not is no page
    When the browser opens the address "/nosuchtype"
    Then there is no such page
