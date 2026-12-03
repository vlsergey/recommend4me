Feature: The user's word on a work's fields
  The user corrects a field of a work — its title, a text, a number its site keeps — over the site's word, which stays as
  it was, and takes the correction back. A field the site does not keep is refused. The answers an older version kept
  on a site's own values, before the layer had a facet of them, are the layer's from the next start. Of the content
  type of two sites ("penned").

  Scenario: A title the user corrects is the work's title till taken back, a field of no site refused
    Given the extension sends a page of the work "fc1" of "penneda"
    When the user corrects the field "title" of the work "fc1" of "penneda" to "The tale told right"
    Then the work "fc1" of "penneda" is titled "The tale told right", the user's word
    When the user takes back the correction of the field "title" of the work "fc1" of "penneda"
    Then the work "fc1" of "penneda" is titled "A tale of fc1", the site's word
    And the user's correction of the field "number:nothing" of the work "fc1" of "penneda" is refused

  Scenario: The answers an older version kept on a site's own values go to the layer's at a start, others stay
    Given the extension sends a page of the work "fc2" of "penneda"
    And an older version kept the user's word that the work "fc2" of "penneda" has the site's "tag" "lighthouses"
    And an older version kept the user's word that the work "fc2" of "penneda" has the site's "series" "harbour-tales"
    When the application starts
    Then the work "fc2" of "penneda" has the user's word that it has the "tags" named "lighthouses"
    And the work "fc2" of "penneda" has the user's word on the site's "tag" "lighthouses" no more
    And the work "fc2" of "penneda" keeps the user's word on the site's "series" "harbour-tales" as it was
