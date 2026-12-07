Feature: The progress of a long work told in the log
  Any work that may run long tells the log how much of it is done and when it is expected to end at the pace it has
  gone, once an interval at most — a minute in the application —, and once as it ends (owner, 2026-12-01); of a total
  not known, how much is done alone. The scenarios' works tell it every moment: no scenario waits a minute. A time the
  log tells stands as "…".

  Scenario: A work tells how much of it is done and when it is to end, and then its end
    When a work of 4 things, telling its progress every moment, goes:
      | done | ends | the log tells                           |
      | 1    |      | 1 of 4 done (25 %) in …, to end in …, at … |
      | 3    | yes  | 4 of 4 done in …                        |

  Scenario: A work of a total not known tells how much of it is done alone
    When a work of a total not known, telling its progress every moment, goes:
      | done | ends | the log tells                     |
      | 3    |      | 3 done in …, the total not known |
