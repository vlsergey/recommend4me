Feature: The pages the browser extension sends
  The extension asks which pages of which site to send and where the extension of the application is; the pages it
  sends are listed, the latest first, one its site's reader failed on told not read and read again at every start till
  it is read; on the iPad, where no extension is installed, a script put together of the
  extension's own scripts does its work, calling the application at the address it was asked for at. Of the content type
  of two sites ("penned").

  Scenario: The extension is told what to send, a page sent is the latest, the iPad's script calls the address asked at
    When the extension asks which pages to send
    Then it is told the pages of "penneda" to send
    And it is told the folder of the extension and its version
    When the extension sends the works of "penneda":
      | work |
      | cp1  |
    Then the page of the work "cp1" of "penneda" is the latest sent, titled "A tale of cp1"
    When the iPad asks for its script at "https://pad.example"
    Then the script calls the application at "https://pad.example" and runs on the pages of "penneda.example"

  Scenario: A client of the networks let in chooses no address of the iPad's script: the proxy's headers believed of this machine alone
    When a client at "100.64.0.7" asks for the script at "pc.example:8095" naming the address "https://elsewhere.example"
    Then the script calls the application at "http://pc.example:8095" and runs on the pages of "penneda.example"

  Scenario: A page the site's reader failed on is kept unread, read again at every start till it is read
    Given the reader of "penneda" fails on every page
    When the extension sends the works of "penneda":
      | work |
      | cp2  |
    Then the latest page sent is of the work "cp2" of "penneda", not read
    When the application starts again
    Then the latest page sent is of the work "cp2" of "penneda", not read
    When the reader of "penneda" is mended
    And the application starts again
    Then the page of the work "cp2" of "penneda" is the latest sent, titled "A tale of cp2"
