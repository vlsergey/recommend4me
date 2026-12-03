Feature: The pages the browser extension sends
  The extension asks which pages of which site to send and where the extension of the application is; the pages it
  sends are listed, the latest first; on the iPad, where no extension is installed, a script put together of the
  extension's own scripts does its work, calling the application at the address it was asked for at. Of the content type
  of two sites ("penned").

  Scenario: The extension is told what to send, a page sent is the latest, the iPad's script calls the address asked at
    When the extension asks which pages to send
    Then it is told the pages of "penneda" to send
    And it is told the folder of the extension and its version
    When the extension sends a page of the work "cp1" of "penneda"
    Then the page of the work "cp1" of "penneda" is the latest sent, titled "A tale of cp1"
    When the iPad asks for its script at "https://pad.example"
    Then the script calls the application at "https://pad.example" and runs on the pages of "penneda.example"
