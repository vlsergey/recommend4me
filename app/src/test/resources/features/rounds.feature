Feature: The rounds the application does again and again as it runs
  The files of the databases compacted when mostly unused, the requests stalled told in the log: each goes round in the
  application by itself, here when the scenario says.

  Scenario: Every round of the application goes round once
    When the application's rounds go round
    Then the rounds gone are "compaction, requestStalls"
