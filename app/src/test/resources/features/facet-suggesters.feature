Feature: What every suggester offers of a value the user only ever said no to
  A suggester learns a facet of a site of the works the user answered on. A value the user said no to again and again,
  and yes never, is offered by every suggester installed as one the work more likely has not than has — never at the
  chance of every value the user said yes to (2026-12-03: the tag "W" of aff, said no to six times and yes never, was
  offered at 0.66, the share of yes among the user's answers on the tags; of ficbook's 4371 answers on the tags of its
  201 works, six of "W"). Of a site of its own ("suggestsite"), every suggester of the build chosen on the page of the
  models in turn, the one it learnt by chosen last.

  @ci
  Scenario: A tag said no to six times and yes never, of thousands of answers, is offered below even odds by every suggester
    Given the site "suggestsite" has 60 works of 25 tags each of 1500, the user answering on every one alike
    And the site "suggestsite" gives one work the tag "w"
    And the user answers on 6 works of each of "suggestsite":
      | work | field | value | answer |
      | sg#  | tags  | w     | no     |
    # Every suggester of the build
    Then the models of "books" are:
      | model               | fitted by     | methods                                    |
      | tags of suggestsite | naive-bayes-1 | counting, bilinear-2, knn-1, naive-bayes-1 |
    When the user presses on the page of the models of "books":
      | press             | of                  | value      |
      | choose the method | tags of suggestsite | bilinear-2 |
    And the background has run
    Then the work "sg8" of "suggestsite" is offered its tags:
      | w | below even odds |
    When the user presses on the page of the models of "books":
      | press             | of                  | value    |
      | choose the method | tags of suggestsite | counting |
    And the background has run
    Then the work "sg8" of "suggestsite" is offered its tags:
      | w | below even odds |
    When the user presses on the page of the models of "books":
      | press             | of                  | value |
      | choose the method | tags of suggestsite | knn-1 |
    And the background has run
    Then the work "sg8" of "suggestsite" is offered its tags:
      | w | below even odds |
    When the user presses on the page of the models of "books":
      | press             | of                  | value         |
      | choose the method | tags of suggestsite | naive-bayes-1 |
    And the background has run
    Then the work "sg8" of "suggestsite" is offered its tags:
      | w | below even odds |
