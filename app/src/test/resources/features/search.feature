@ci
Feature: The search of the works by their words and their meaning
  The works found for a line are read against the line by the reranker, when the user has one: what it says of a
  work is a feature of the order, the page shown anew as it reads them.

  Scenario: The words of the site alone are searchable even after answers and a restart
    Given the site "penneda" has the works:
      | work | title    | authors           |
      | sic1 | Daybreak | sic-ann:Amarantha |
    When the user answers on the works of "penneda":
      | work | field      | value        | answer |
      | sic1 | characters | Zorathiel    | yes    |
    Then the search of "penned" by "Zorathiel" finds the work "sic1" of "penneda": not by its words
    And the search of "penned" by "Amarantha" finds the work "sic1" of "penneda": by its words
    When the application starts again
    Then the search of "penned" by "Zorathiel" finds the work "sic1" of "penneda": not by its words

  Scenario: A site field and a chapter remain searchable when the other changes
    Given the site "penneda" has the works:
      | work | title      | authors          |
      | sic2 | Lighthouse | sic-bob:Bertrand |
    And the work "sic2" of "penneda" has the chapters:
      """
      A sailor counts the emeralds.
      """
    Then the search of "penned" by "lighthouse" finds the work "sic2" of "penneda": by its words
    And the search of "penned" by "emeralds" finds the work "sic2" of "penneda": by its words
    When the site "penneda" has the works:
      | work | title   | authors          |
      | sic2 | Harbour | sic-bob:Bertrand |
    Then the search of "penned" by "harbour" finds the work "sic2" of "penneda": by its words
    And the search of "penned" by "emeralds" finds the work "sic2" of "penneda": by its words
    And the search of "penned" by "lighthouse" finds the work "sic2" of "penneda": not by its words
    # Same lengths, word counts and character classes
    When the work "sic2" of "penneda" has the chapters:
      """
      A sailor counts the diamonds.
      """
    Then the search of "penned" by "harbour" finds the work "sic2" of "penneda": by its words
    And the search of "penned" by "diamonds" finds the work "sic2" of "penneda": by its words
    And the search of "penned" by "emeralds" finds the work "sic2" of "penneda": not by its words

  Scenario: The works found are read against the line by the reranker
    Given the site "penneda" has the works:
      | work | title                  | authors      |
      | sk1  | The dragon of the hill | sk-hero:Hero |
    And the user answers on the works of "penneda":
      | work | field     | value | answer |
      | sk1  | languages | en    | yes    |
    And the work "sk1" of "penneda" has the chapters:
      """
      The dragon sleeps on the hill. The hero walks on.

      The hero walks on the hill, the dragon sleeps.
      """
    And the site "penneda" has the works:
      | work | title    | authors      |
      | sk2  | The hill | sk-hero:Hero |
    And the user answers on the works of "penneda":
      | work | field     | value | answer |
      | sk2  | languages | en    | yes    |
    And the work "sk2" of "penneda" has the chapters:
      """
      The hero walks on. The hill sleeps.
      """
    And the reranker's model is in the folder of the models
    Then the search of "penned" by "hill" finds:
      | work | reranker |
      | sk1  | read     |
      | sk2  | read     |
    # A start forgets the words of a reranker of another model alone: the reranker's own are shown still
    When the application starts again
    Then the search of "penned" by "hill" finds:
      | work | reranker |
      | sk1  | read     |
      | sk2  | read     |

  Scenario: A work's language is told by its texts as they are written and answered on as an agent answers, the user's kept
    The application tells the language of a work's texts as its chapters are written, read in their order till it is
    sure, and the work's field of its language is answered on by it where the work says another - "AI", the user's
    word left as it is; the search stems the work's words as that language.
    Given the site "penneda" has the works:
      | work | title     | authors       |
      | sz1  | Кузнец    | sz-ann:Ann Ro |
      | sz2  | Кузница   | sz-ann:Ann Ro |
    And the user answers on the works of "penneda":
      | work | field     | value | answer |
      | sz2  | languages | en    | yes    |
    And the work "sz1" of "penneda" has the chapters:
      """
      Дракон прилетел в деревню на рассвете, и жители проснулись от его рёва. Старый кузнец вышел первым.

      Никто не знал, чего хочет зверь, но все понимали, что сегодня всё изменится навсегда, и прежняя жизнь уже не
      вернётся, как бы они ни старались её удержать, и кузнецы ковали мечи до самой ночи.
      """
    And the work "sz2" of "penneda" has the chapters:
      """
      Дракон прилетел в деревню на рассвете, и жители проснулись от его рёва. Старый кузнец вышел первым.

      Никто не знал, чего хочет зверь, но все понимали, что сегодня всё изменится навсегда, и прежняя жизнь уже не
      вернётся, как бы они ни старались её удержать, и кузнецы ковали мечи до самой ночи.
      """
    Then the answers on the work "sz1" of "penneda" are said by:
      | field     | value | by                     | answer |
      | languages | ru    | opennlp/langdetect-183 | yes    |
    And the answers on the work "sz2" of "penneda" are said by:
      | field     | value | by       | answer |
      | languages | en    | the user | yes    |
    And the search of "penned" by "кузнецами" finds:
      | work | by    |
      | sz1  | words |
      | sz2  | words |

  Scenario: A work found by the words of a chapter not read with it is shown with that chapter, its words marked
    Of the chapters of a work, those of the passage nearest to the line by meaning are read with its document; the
    words of the line said together in another are found there, read as the index asks for them.
    Given the site "penneda" has the works:
      | work | title | authors        |
      | sl1  | Night | sl-ann:Ann Sol |
    And the user answers on the works of "penneda":
      | work | field     | value | answer |
      | sl1  | languages | en    | yes    |
    And the work "sl1" of "penneda" has the chapters:
      """
      Lantern.

      The lantern by the harbour glowed all night long.
      """
    Then the search of "penned" by "lantern harbour" finds:
      | work | found in | by    | marked                 |
      | sl1  | part:p1  | words | lantern by the harbour |

  Scenario: A word the site hyphenated by soft hyphens is found by the word as it is read, and marked whole
    The sites hyphenate their texts by soft hyphens, which nobody sees. The texts are kept as the site gave them, and
    the search reads them normalized: the letters around one a word, the place found marked from its first letter to
    its last.
    Given the site "penneda" has the works:
      | work | title  | authors        |
      | sh1  | Письмо | sh-ann:Ann Owl |
    And the user answers on the works of "penneda":
      | work | field     | value | answer |
      | sh1  | languages | ru    | yes    |
    And the work "sh1" of "penneda" has the chapters, "¦" standing for a soft hyphen:
      """
      Гел¦лерт Грин¦де¦вальд пишет письмо из Нур¦мен¦гарда.
      """
    Then the search of "penned" by "Нурменгарда" finds:
      | work | by    | marked      |
      | sh1  | words | Нурменгарда |

  Scenario: The order of the works found is learnt of the user's word on the snippets they were shown with
    Both works hold every word of the line, found by them whatever the closeness by meaning learnt of the words on
    them: of a work found by its meaning alone, a snippet judged not to answer is pushed below the floor of the meaning
    as the search learns of it, and is found no more when the line is searched again.
    Given the site "penneda" has the works:
      | work | title     | authors        |
      | sj1  | The ferry | sj-ann:Ann Lin |
    And the user answers on the works of "penneda":
      | work | field     | value | answer |
      | sj1  | languages | en    | yes    |
    And the work "sj1" of "penneda" has the chapters:
      """
      The ferry crosses the bay at dawn.
      """
    And the site "penneda" has the works:
      | work | title | authors      |
      | sj2  | Gulls | sj-bo:Bo Lin |
    And the user answers on the works of "penneda":
      | work | field     | value | answer |
      | sj2  | languages | en    | yes    |
    And the work "sj2" of "penneda" has the chapters:
      """
      Gulls circle over the bay, and the ferry waits.
      """
    Then the search of "penned" by "ferry bay" finds:
      | work |
      | sj1  |
      | sj2  |
    When the user judges the snippets the works are shown with:
      | work | fit  |
      | sj1  | fits |
      | sj2  | not  |
    And the user has the search of "penned" learn anew
    And the background has run
    Then the search of "penned" weighs the features the works are found by

  Scenario: Of more windows near the line than it reads, the reranker reads a work of none of them by its passage nearest
    The reranker reads the 1 000 windows nearest to the line, a portion at a time, the order so far shown after every
    portion but the last; a work found whose windows are all farther is read by its document, its passage nearest to
    the line among it. Of a content type of its own ("chaptered").
    Given the site "chapteredsite" has the work "cw1" titled "Logbook" of 1050 chapters, each:
      """
      lantern harbour
      """
    And the site "chapteredsite" has the work "cw2" titled "Harbour" of 1 chapters, each:
      """
      The lantern of the old harbour, and the boats.
      """
    And the reranker's model is in the folder of the models
    Then the search of "chaptered" by "lantern harbour" finds:
      | work | reranker |
      | cw1  | read     |
      | cw2  | read     |
