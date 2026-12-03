Feature: The progress of a long work told in the log
  Any work that may run long tells the log how much of it is done and when it is expected to end at the pace it has
  gone, once an interval at most — a minute in the application —, and once as it ends (owner, 2026-12-01); of a total
  not known, how much is done alone. The scenarios' works tell it every moment: no scenario waits a minute.

  Scenario: A work tells how much of it is done and when it is to end, and then its end
    Given a work of 4 things telling its progress every moment
    When 1 of them is done
    Then the log tells "1 of 4 done (25 %)" and when the work is to end
    When the other 3 are done and the work ends
    Then the log tells "4 of 4 done"

  Scenario: A work of a total not known tells how much of it is done alone
    Given a work of a total not known telling its progress every moment
    When 3 of them are done
    Then the log tells "3 done" and that the total is not known
