Feature: The screens of the interface are addresses of their own
  A screen is a link, opened in a tab of its own and kept in the history: every address of a screen is the same page of
  the interface, which shows the screen its address names. The works of a content type are at its id — of a type there
  is; an address of no type is no page.

  Scenario: The address of a screen, of a type's works and of its works of a universe opens the interface
    Then the browser opening the addresses shows:
      | /universes         | the interface |
      | /tags/books        | the interface |
      | /penned            | the interface |
      | /penned/universe/7 | the interface |

  Scenario: The address of a type there is not is no page
    Then the browser opening the addresses shows:
      | /nosuchtype | no page |
