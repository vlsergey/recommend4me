Feature: The user's word on a work's fields
  The user corrects a field of a work — its title, a text, a number its site keeps — over the site's word, which stays as
  it was, and takes the correction back. A field the site does not keep is refused. Of the content type of two sites
  ("penned").

  Scenario: A title the user corrects is the work's title till taken back, a field of no site refused
    Given the extension sends a page of the work "fc1" of "penneda"
    When the user corrects the field "title" of the work "fc1" of "penneda" to "The tale told right"
    Then the work "fc1" of "penneda" is titled "The tale told right", the user's word
    When the user takes back the correction of the field "title" of the work "fc1" of "penneda"
    Then the work "fc1" of "penneda" is titled "A tale of fc1", the site's word
    And the user's correction of the field "number:nothing" of the work "fc1" of "penneda" is refused

  Scenario: A text the user corrects is shown as the user's word, the site's text kept beside it
    Given the extension sends a page of the work "fc2" of "penneda"
    When the user corrects the field "text:annotation" of the work "fc2" of "penneda" to "A tale told right"
    Then the work's text "annotation" is "A tale told right", the user's word, the site's "A tale" kept
    And the user's correction of the field "text:nothing" of the work "fc2" of "penneda" is refused
