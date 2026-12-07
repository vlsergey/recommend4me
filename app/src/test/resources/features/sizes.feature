Feature: The sizes of the works, in words and in characters
  A site states how long a work is in words or in characters; the other is worked out by how many words a site item has
  to a character — a model learnt of the works' kept texts, of how a site counts the characters of a text it states
  the characters of, of the items of one work where one site states the words and another the characters, and of what
  the other texts of a work's authors are made of. Of a content type of its own ("sized") and its two sites, which name
  the works' authors: "sizeda" states the words of a work, "sizedb" its characters. Of one example alone, another type
  ("sizes") and its two sites, "sizesa" stating the words and "sizesb" the characters: the model learns of their works
  alone, of no other scenario's chapters (one of them taught it 1 234 words of 6 000 characters, 2026-11-25).

  Scenario: The words to a character learnt of every source of them, and the size a site does not state worked out
    Given the site "sizeda" has the works:
      | work | title | authors         | numbers   | fandoms         |
      | sz1  | Rain  | sz-ann:Ann Rain | words=30  | weather:Weather |
      | sz2  | Snow  | sz-ann:Ann Rain |           |                 |
      | sz6  | Wind  | sz-dan:Dan Wind |           |                 |
      | sz4  | Hail  | sz-cy:Cy Hail   | words=500 |                 |
    And the site "sizedb" has the works:
      | work | title | authors           | numbers    | fandoms         |
      | sz7  | Wind  | sz-dan-w:Dan Wind |            |                 |
      | sz5  | Hail  | sz-cy-h:Cy Hail   | chars=3000 |                 |
      | sz3  | Rain  | sz-bob:Bob Fog    | chars=90   | weather:Weather |
      | sz8  | Dew   | sz-eve:Eve Dew    | chars=70   |                 |
    And the user answers on the works of "sizeda":
      | work | field     | value | answer |
      | sz1  | languages | ru    | yes    |
      | sz2  | languages | ru    | yes    |
      | sz6  | languages | ru    | yes    |
    And the user answers on the works of "sizedb":
      | work | field     | value | answer |
      | sz7  | languages | ru    | yes    |
      | sz3  | languages | ru    | yes    |
      | sz8  | languages | ru    | yes    |
    And the work "sz1" of "sizeda" has the chapters:
      """
      Дождь шёл весь день, и город был серым. Она смотрела в окно и молчала.

      Потом она надела плащ и вышла на улицу, где никого не было.
      """
    And the work "sz2" of "sizeda" has the chapters:
      """
      Снег, снег, снег — бесконечный, тихий, белый; и все спали, и только дети, смеясь, лепили снеговиков!
      """
    And the work "sz6" of "sizeda" has the chapters:
      """
      Ветер гнал облака над полем. Старый дом скрипел, и собака пряталась под крыльцом.
      """
    And the work "sz7" of "sizedb" has the chapters:
      """
      Ветер гнал облака над полем, старый дом скрипел. Собака пряталась под крыльцом до самой ночи.
      """
    And the work "sz3" of "sizedb" has the chapters:
      """
      Туман лёг на реку рано утром. Лодки стояли у берега, и рыбаки ждали, когда он уйдёт.
      """
    And the work "sz8" of "sizedb" has the chapters:
      """
      Роса блестела на траве, и птицы пели в саду; утро было тихим.
      """
    And the user says of the pairs of works of "sized":
      | first         | second        | word |
      | sz6 of sizeda | sz7 of sizedb | SAME |
      | sz4 of sizeda | sz5 of sizedb | SAME |
    When the user grades the work "sz1" of "sizeda" 5
    And the user grades the work "sz3" of "sizedb" 1
    And the user grades the work "sz6" of "sizeda" 4
    And the user grades the work "sz4" of "sizeda" 2
    And the user grades the work "sz2" of "sizeda" 3
    And the user grades the work "sz8" of "sizedb" 2
    And the user has the model of the grades of "sized" fitted
    Then the model of the words to a character of "sized" learnt how "sizedb" counts the characters and what the authors' other texts tell
    And the explanation of the work "sz1" of "sizeda" tells what its words move it by
    When the user has the worth of every part of the input of "sized" measured
    Then the worth of the parts of "sized" tells what the words of the works are worth
    When the user looks for the duplicates of the works of "sized"
    Then the pair of works "sz1 of sizeda" and "sz3 of sizedb" of "sized" shows side by side:
      | field      | first         | second        |
      | work       | sz1 of sizeda | sz3 of sizedb |
      | words      | stated        | worked out    |
      | characters | worked out    | stated        |
    And the pair of works "sz1 of sizeda" and "sz8 of sizedb" of "sized" shows side by side:
      | field      | first         | second        |
      | work       | sz1 of sizeda | sz8 of sizedb |
      | words      | stated        | worked out    |
      | characters | worked out    | stated        |

  Scenario: A size a site tells anew of a work whose page is otherwise the same is the one the list filters by
    Given the site "sizeda" has the works:
      | work | title | authors         | numbers   |
      | sz9  | Mist  | sz-fay:Fay Mist | words=200 |
    Then the list of "sized" of 100 to 300 words of "sizeda" shows:
      | work | listed |
      | sz9  | yes    |
    When the site "sizeda" has the works:
      | work | title | authors         | numbers   |
      | sz9  | Mist  | sz-fay:Fay Mist | words=400 |
    Then the list of "sized" of 300 to 500 words of "sizeda" shows:
      | work | listed |
      | sz9  | yes    |
    And the list of "sized" of 100 to 300 words of "sizeda" shows:
      | work | listed |
      | sz9  | no     |

  Scenario: The words to a character of one example: the size a site does not state worked out by its ratio
    Given the extension sends the works of "sizesa":
      | work | title         | numbers   |
      | z1   | The Long Road | words=900 |
    And the site "sizesa" gives the text of the work "z1": the word "слово" 1000 times
    And the extension sends the works of "sizesb":
      | work | title          | numbers    |
      | z2   | The Short Road | chars=6000 |
    When the background has run
    Then the text of the work "z1" of "sizesa" is counted 1000 words of 6000 characters
    And the pair of works "z1 of sizesa" and "z2 of sizesb" of "sizes" shows side by side:
      | field      | first                   | second                 |
      | words      | 900                     | 950 to 1050 worked out |
      | characters | 5300 to 5500 worked out | 6000                   |
    When the user says of the pairs of works of "sizes":
      | first        | second       | word      |
      | z1 of sizesa | z2 of sizesb | DIFFERENT |
    And the user looks for the duplicates of the works of "sizes"
    Then the search of the duplicates of "sizes" kept the pair of works "z1 of sizesa" and "z2 of sizesb" as of 900 words and of 950 to 1050 words
    When the site "sizesa" gives the text of the work "z1": the word "слово" 1 time
    Then the text of the work "z1" of "sizesa" is counted 1 word of 5 characters
