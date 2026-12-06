Feature: The pictures of the works, from the site to the model
  A site's page lists a work's pictures; they are downloaded, analysed by the picture encoder — the status telling how
  far it is, as the analysis tells it —; the user marks a picture of a graded work "I would pick the work for this",
  the model learns of it, a work of a picture alike shows the match and one of other pictures none; a match said "not
  that" is no longer offered.

  Scenario: Pictures are downloaded and analysed, a marked one is matched in a work of a picture alike
    # The marked work's picture alone of its colour; the other works' each of a colour of its own
    Given the site "alpha" has 8 works "pm", by turns of the land graded 1 and of the sea graded 5, each of a picture of a colour of its own but "pm2" of the colour "182848"
    # The catalogue the strength of a likeness is measured among: a picture alike is a surprise among many
    And the site "alpha" has 30 works "pmf" more, each of a picture of a colour of its own
    And the site "alpha" has the work "pmx" titled "Gale" of the tags "sea", its picture of the colour "182849"
    And the site "alpha" has the work "pmy" titled "Barn" of the tags "land", its picture of the colour "40A030"
    When the background has run
    Then the status tells 40 pictures analysed at least, none left waiting
    When the user marks the picture 0 of the work "pm2" of "alpha" as one to pick the work for
    And the user has the model of the grades of "books" fitted
    Then the work "pmx" of "alpha" shows its picture alike the picture marked of "pm2"
    And the work "pmy" of "alpha" shows no picture alike the picture marked of "pm2"
    When the user says the picture of the work "pmx" of "alpha" is not alike the picture marked of "pm2"
    And the background has run
    Then the work "pmx" of "alpha" no longer offers its picture as alike the picture marked of "pm2"
    And the user takes back the mark of the picture 0 of the work "pm2" of "alpha"
    And the user takes back the grades of the works "pm1, pm2, pm3, pm4, pm5, pm6, pm7, pm8" of "alpha"
