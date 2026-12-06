Feature: A site's pages kept, read again, and loaded on the user's press alone
  The pages a site's plugin keeps are read again when its way of reading them changes; when the site changed the form
  of its pages, a page is read by the way of the day it was downloaded, and again only when that way is another than
  the one that read it - not when a way of later pages changes. A work graded asks the site for nothing: its page is
  loaded on the user's press alone. The site "alpha" reads its pages in upper case by its way 2.

  Scenario: The kept pages are read again when the way of reading them changes
    Given the site "alpha" has the work "a7" titled "Quiet harbour" of the tags "harbour"
    When the way of reading the pages of "alpha" changes, the pages kept read again
    Then the work "a7" of "alpha" is titled "QUIET HARBOUR"

  Scenario: A kept page is read by the way of reading of the day it was downloaded
    Given the site "alpha" has the work "a10" titled "Calm bay" of the tags "harbour"
    When the site "alpha" changes the form of its pages from tomorrow, the pages kept read again
    Then the work "a10" of "alpha" is titled "Calm bay"
    When the site "alpha" changed the form of its pages since yesterday, the pages kept read again
    Then the work "a10" of "alpha" is titled "CALM BAY"

  Scenario: A work graded asks the site for nothing
    Given the site "beta" has the work "b5" titled "Deep" of the tags "depth"
    When the user grades the work "b5" of "beta" 5
    And the background has run
    Then the page of the work "b5" of "beta" was never loaded on its own
    And the user takes back the grades of the works "b5" of "beta"
