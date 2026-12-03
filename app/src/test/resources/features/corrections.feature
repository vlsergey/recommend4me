Feature: The user's word on a work's fields
  The user corrects a field of a work — its title, a text, a number its site keeps — over the site's word, which stays as
  it was, and takes the correction back. A field the site does not keep is refused. A value of a field is added by its
  name or picked of those found by a piece of it: a name the dictionary has not is a value of its own, but of a field of
  the dictionary's entries alone. The answers an older version kept on a site's own values, before the layer had a
  facet of them, are the layer's from the next start. Of the content type of two sites ("penned").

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

  Scenario: A character the dictionary has not is added by its name, found by a piece of it, and paired with another
    Given the extension sends a page of the work "fv1" of "penneda"
    And the extension sends a page of the work "fv2" of "penneda"
    And the extension sends a page of the work "fv3" of "penneda"
    And the extension sends a page of the work "fv6" of "penneda"
    When the user adds to the work "fv1" of "penneda" the "characters" named "Captain Nemo"
    # Named again, the character made up before
    And the user adds to the work "fv2" of "penneda" the "characters" named "captain nemo"
    Then the "characters" of "penneda" found by "nemo" are "Captain Nemo" of 2 works
    When the user adds to the work "fv1" of "penneda" the "pairings" "pair:captain nemo|ned land"
    And the user adds to the work "fv2" of "penneda" the "pairings" "pair:captain nemo|ned land"
    And the user says it is not clear whether the work "fv3" of "penneda" has the pairing "pair:captain nemo|ned land"
    And the user says it is not clear whether the work "fv6" of "penneda" has the pairing "pair:captain nemo|ned land"
    Then the pairing "pair:captain nemo|ned land" is named "captain nemo / ned land", said of 2 works and not clear of 2
    # Said of works of both sites: the models of the pairings of both learn it, weighed by the larger
    Given the extension sends a page of the work "fv7" of "pennedb"
    And the extension sends a page of the work "fv8" of "pennedb"
    When the user adds to the work "fv7" of "pennedb" the "pairings" "pair:captain nemo|ned land"
    And the user adds to the work "fv8" of "pennedb" the "pairings" "pair:captain nemo|ned land"
    And the background has run
    Then the pairing "pair:captain nemo|ned land" is weighed by the models of the sites

  Scenario: A universe is added by its name, a name of no universe refused; a character of it found by its name
    Given the user adds the universe "U1" of "fake"
    And the extension sends a page of the work "fv4" of "pennedb"
    When the user adds to the work "fv4" of "pennedb" the "universe" named "Space opera"
    Then the work "fv4" of "pennedb" has the "universe" "Space opera"
    And adding to the work "fv4" of "pennedb" the "universe" named "Nowhere land" is refused, no value of the dictionary
    # A character of the dictionary, of no work yet, is a value to pick all the same
    And the "characters" of "pennedb" found by "pilot" are "Pilot" of 0 works

  Scenario: The answers an older version kept on a site's own values go to the layer's at a start, others stay
    Given the extension sends a page of the work "fc2" of "penneda"
    And an older version kept the user's word that the work "fc2" of "penneda" has the site's "tag" "lighthouses"
    And an older version kept the user's word that the work "fc2" of "penneda" has the site's "series" "harbour-tales"
    When the application starts
    Then the work "fc2" of "penneda" has the user's word that it has the "tags" named "lighthouses"
    And the work "fc2" of "penneda" has the user's word on the site's "tag" "lighthouses" no more
    And the work "fc2" of "penneda" keeps the user's word on the site's "series" "harbour-tales" as it was
