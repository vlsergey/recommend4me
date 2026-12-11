@ci
Feature: The pictures of the works, from the site to the model
  A site's page lists a work's pictures; they are downloaded, analysed by the picture encoder — the status telling how
  far it is, as the analysis tells it —; the user marks a picture of a graded work "I would pick the work for this",
  the model learns of it, a work of a picture alike shows the match and one of other pictures none; a match said "not
  that" is no longer offered.

  Scenario: Pictures are downloaded and analysed, a marked one is matched in a work of a picture alike
    # The marked work's picture alone of its colour; the other works' each of a colour of its own. The catalogue the
    # strength of a likeness is measured among: a picture alike is a surprise among many
    Given the host of the pictures gives:
      | picture  | as                  | count |
      | pm#.png  | a colour of its own | 8     |
      | pmf#.png | a colour of its own | 30    |
      | pm2.png  | the colour 182848   |       |
      | pmx.png  | the colour 182849   |       |
      | pmy.png  | the colour 40A030   |       |
    And the site "alpha" has the works:
      | work | title    | tags | annotation | pictures |
      | pm1  | Voyage 1 | land | A tale     | pm1.png  |
      | pm2  | Voyage 2 | sea  | A tale     | pm2.png  |
      | pm3  | Voyage 3 | land | A tale     | pm3.png  |
      | pm4  | Voyage 4 | sea  | A tale     | pm4.png  |
      | pm5  | Voyage 5 | land | A tale     | pm5.png  |
      | pm6  | Voyage 6 | sea  | A tale     | pm6.png  |
      | pm7  | Voyage 7 | land | A tale     | pm7.png  |
      | pm8  | Voyage 8 | sea  | A tale     | pm8.png  |
    And the user grades the works of "alpha":
      | work               | grade |
      | pm1, pm3, pm5, pm7 | 1     |
      | pm2, pm4, pm6, pm8 | 5     |
    And the site "alpha" has 30 works of each of:
      | work | title   | tags | annotation | pictures |
      | pmf# | Other # | land | A tale     | pmf#.png |
    And the site "alpha" has the works:
      | work | title | tags | annotation | pictures |
      | pmx  | Gale  | sea  | A tale     | pmx.png  |
      | pmy  | Barn  | land | A tale     | pmy.png  |
    When the background has run
    Then the status tells 40 pictures analysed at least, none left waiting
    When the user marks the picture 0 of the work "pm2" of "alpha" as one to pick the work for
    And the user has the model of the grades of "books" fitted
    Then the work "pmx" of "alpha" shows its pictures alike those marked of "pm2":
      | said    |
      | nothing |
    And the work "pmy" of "alpha" shows its pictures alike those marked of "pm2":
      | said |
    When the user says the picture of the work "pmx" of "alpha" is unlike the one marked of "pm2"
    And the background has run
    Then the work "pmx" of "alpha" shows its pictures alike those marked of "pm2":
      | said |
    And the user takes back the mark of the picture 0 of the work "pm2" of "alpha"
    And the user grades the works of "alpha":
      | work                                   | grade      |
      | pm1, pm2, pm3, pm4, pm5, pm6, pm7, pm8 | taken back |
