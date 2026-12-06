Feature: The rounds the application does again and again as it runs, and the threads it runs them on
  The files of the databases compacted when mostly unused, the requests stalled told in the log: each goes round in the
  application by itself, here when the scenario says. The background's threads as the application makes them: what is
  started runs on a thread of its own, awaited or interrupted; what is begun later begins once its delay passes, or
  never when taken back; the rounds go on after a round that failed, till they are stopped; what runs side by side
  gives every result in the order asked, and a failure its own cause.

  Scenario: Every round of the application goes round once
    When the application's rounds go round
    Then the rounds gone are "compaction, requestStalls"

  Scenario: The background's threads start, begin later, go round and run side by side
    # The background of the application as it runs outside the tests, its threads: the scenarios hold theirs
    Given the background's threads, made as the application makes them
    Then a work started runs on a thread of its own, awaited
    And a work started and waiting ends once interrupted
    And a work begun later begins once its delay passes
    When a work begun later is taken back before its time
    Then the rounds go on after a round that failed, till they are stopped
    And the works side by side give every result in the order asked, a failure its own cause, none of nothing
    And the work taken back never began
