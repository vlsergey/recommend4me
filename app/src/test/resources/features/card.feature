Feature: The card lost to the application
  A sticky error of the card's context — an illegal access of memory, CUDA error 700 — is not got over in the process:
  the work goes on the processor, the status tells the card lost, and the application stops and ends with the code
  run.bat starts it again of, the card made anew. Lost again within an hour of the start made for it, it starts nothing
  again: it goes on without the card till the user starts it, never a start after a start.

  Scenario: The card lost, the application starts itself again; lost again soon after that start, it goes on without it
    When the card is lost to the application by the CUDA error 700
    Then the status tells the card lost by the CUDA error 700, the application starting itself again: it ends with the code run.bat starts it again of
    When the application starts again
    And the card is lost to the application by the CUDA error 700
    Then the status tells the card lost by the CUDA error 700, the application going on without it: it does not end

  Scenario: A process ended at once ends with the code run.bat starts the application again of
    Then a process of its own ended at once with the code of the card lost ends with the code run.bat starts the application again of
