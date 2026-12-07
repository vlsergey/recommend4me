Feature: The fields the model works out of a work its site is silent of
  Of a work whose site says nothing of its kind nor of its age rating, the model learnt of the works the user answered
  on works them out: the kind of the works alike it suggested on the site's page of the work, to be said by the user;
  the age rating given it — every work has one, the likeliest however unlikely. Of a site of its own ("layersite").

  Scenario: A work of no kind is suggested the kind of the works alike it, one alike none given its likeliest age rating
    Given the site "layersite" has 6 works of each of:
      | work  | annotation                                        |
      | farm# | A farmer ploughs the field of the village at dawn |
    And the site "layersite" has 6 works of each of:
      | work   | annotation                                         |
      | fleet# | The starship pilot fights the alien fleet in orbit |
    When the user answers on 6 works of each of "layersite":
      | work   | field      | value   | answer |
      | farm#  | kind       | Реализм | yes    |
      | fleet# | kind       | Фанфик  | yes    |
      | farm#  | age-rating | g       | yes    |
      | fleet# | age-rating | nc-17   | yes    |
    And the background has run
    And the site "layersite" has the works:
      | work  | annotation                                        |
      | farm7 | A farmer ploughs the field of the village at dusk |
      | ocean | Whales sing under the cold grey ocean waves       |
    Then the page of the work "farm7" of "layersite" suggests:
      | field | value   | name    |
      | kind  | realism | Реализм |
    And the work "ocean" of "layersite" is offered its age-rating:
      | the one given | unlikely |
