Feature: The pages the browser extension sends
  The extension asks which pages of which site to send and where the extension of the application is; the pages it
  sends are listed, the latest first, one its site's reader failed on told not read and read again at every start till
  it is read; on the iPad, where no extension is installed, a script put together of the
  extension's own scripts does its work, calling the application at the address it was asked for at. Of the content type
  of two sites ("penned").

  Scenario: The extension is told what to send, a page sent is the latest, the iPad's script calls the address asked at
    Then the extension asking what to send is told the pages of "penneda" and the folder of the extension
    When the extension sends the works of "penneda":
      | work |
      | cp1  |
    Then the pages sent last are:
      | site    | work | read | title         |
      | penneda | cp1  | yes  | A tale of cp1 |
    # The proxy on this machine names the address the iPad asked at
    When a client at "127.0.0.1" asks for the script of the iPad at "localhost" naming the address "https://pad.example"
    Then the script calls the application at "https://pad.example" and runs on the pages of "penneda.example"

  Scenario: A client of the networks let in chooses no address of the iPad's script: the proxy's headers believed of this machine alone
    When a client at "100.64.0.7" asks for the script of the iPad at "pc.example:8095" naming the address "https://elsewhere.example"
    Then the script calls the application at "http://pc.example:8095" and runs on the pages of "penneda.example"

  Scenario: A page the site's reader failed on is kept unread, read again at every start till it is read
    Given the plugin of "penneda" is changed to fail on every page
    When the extension sends the works of "penneda":
      | work |
      | cp2  |
    Then the pages sent last are:
      | site    | work | read |
      | penneda | cp2  | no   |
    When the application starts again
    Then the pages sent last are:
      | site    | work | read |
      | penneda | cp2  | no   |
    When the plugin of "penneda" is changed back
    And the application starts again
    Then the pages sent last are:
      | site    | work | read | title         |
      | penneda | cp2  | yes  | A tale of cp2 |
