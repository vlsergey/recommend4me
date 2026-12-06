Feature: A site's catalogue loaded by its jobs, remembered across a start
  A site the application scrapes itself ("beta"): a job of its whole catalogue writes what it read, remembered running
  till its end - a start goes on with it - unless the user stopped it; one job of a source at a time, none of a mode
  the source has not; a job of the updates runs to its end and is not remembered.

  Scenario: A loading of the whole catalogue is remembered running, stopped by the user, and goes on after a start
    When the user starts loading the whole catalogue of "beta"
    Then the loading of "beta" is running
    And no loading of the updates of "beta" can be started
    And no loading of the updates of "alpha" can be started
    And the loading of "beta" is to go on after a start
    When the user cancels the loading of "beta"
    And the background has run
    Then the loading of "beta" ended cancelled
    And the loading of "beta" found 3 new works
    And the site "beta" keeps the work "s3"
    And the loading of "beta" is not to go on after a start
    When the application starts again, its last stop having left the loading of the whole catalogue of "beta" running
    Then the loading of "beta" is running
    When the user cancels the loading of "beta"
    And the background has run
    Then the loading of "beta" ended cancelled

  Scenario: A loading of the updates runs to its end and is not remembered
    When the user loads the updates of "beta"
    Then the loading of "beta" ended with 1 new works and no error
    And the loading of "beta" is not to go on after a start
    And the site "beta" keeps the work "u1"
