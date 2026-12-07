Feature: A site's catalogue loaded by its jobs, remembered across a start
  A site the application scrapes itself ("beta"): a job of its whole catalogue writes what it read, remembered running
  till its end - a start goes on with it - unless the user stopped it; one job of a source at a time, none of a source
  of no jobs; a job of the updates runs to its end and is not remembered.

  Scenario: A loading of the whole catalogue is remembered running, stopped by the user, and goes on after a start
    When the user starts loading the whole catalogue of "beta"
    Then the loading of "beta" shows:
      | state                 | running |
      | goes on after a start | yes     |
    And the user cannot start loading the updates of "beta"
    And the user cannot start loading the updates of "alpha"
    When the user cancels the loading of "beta"
    And the background has run
    Then the loading of "beta" shows:
      | state                 | cancelled |
      | new works             | 3         |
      | goes on after a start | no        |
    And the site "beta" keeps the work "s3"
    When the application starts again, its last stop having left the loading of the whole catalogue of "beta" running
    Then the loading of "beta" shows:
      | state | running |
    When the user cancels the loading of "beta"
    And the background has run
    Then the loading of "beta" shows:
      | state | cancelled |

  Scenario: A loading of the updates runs to its end and is not remembered
    When the user loads the updates of "beta"
    Then the loading of "beta" shows:
      | state                 | done |
      | new works             | 1    |
      | errors                | 0    |
      | goes on after a start | no   |
    And the site "beta" keeps the work "u1"
