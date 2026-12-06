Feature: The sizes of the works, in words and in characters
  A site states how long a work is in words or in characters; the other is worked out by how many words a site item has
  to a character — a model learnt of the works' kept texts, of how a site counts the characters of a text it states
  the characters of, of the items of one work where one site states the words and another the characters, and of what
  the other texts of a work's authors are made of. Of a content type of its own ("sized") and its two sites, which name
  the works' authors: "sizeda" states the words of a work, "sizedb" its characters. Of one example alone, another type
  ("sizes") and its two sites, "sizesa" stating the words and "sizesb" the characters: the model learns of their works
  alone, of no other scenario's chapters (one of them taught it 1 234 words of 6 000 characters, 2026-11-25).

  Scenario: The words to a character learnt of every source of them, and the size a site does not state worked out
    Given the site "sizeda" has the work "sz1" titled "Rain" by the author "sz-ann" named "Ann Rain" in "ru", its page stating "30 words, the fandom Weather":
      """
      Дождь шёл весь день, и город был серым. Она смотрела в окно и молчала.

      Потом она надела плащ и вышла на улицу, где никого не было.
      """
    And the site "sizeda" has the work "sz2" titled "Snow" by the author "sz-ann" named "Ann Rain" in "ru":
      """
      Снег, снег, снег — бесконечный, тихий, белый; и все спали, и только дети, смеясь, лепили снеговиков!
      """
    And the site "sizeda" has the work "sz6" titled "Wind" by the author "sz-dan" named "Dan Wind" in "ru":
      """
      Ветер гнал облака над полем. Старый дом скрипел, и собака пряталась под крыльцом.
      """
    And the site "sizedb" has the work "sz7" titled "Wind" by the author "sz-dan-w" named "Dan Wind" in "ru":
      """
      Ветер гнал облака над полем, старый дом скрипел. Собака пряталась под крыльцом до самой ночи.
      """
    And the user says the work "sz6" of "sizeda" and the work "sz7" of "sizedb" of "sized" are one work
    And the site "sizeda" has the work "sz4" titled "Hail" by the author "sz-cy" named "Cy Hail", its page stating "500 words"
    And the site "sizedb" has the work "sz5" titled "Hail" by the author "sz-cy-h" named "Cy Hail", its page stating "3000 characters"
    And the user says the work "sz4" of "sizeda" and the work "sz5" of "sizedb" of "sized" are one work
    And the site "sizedb" has the work "sz3" titled "Rain" by the author "sz-bob" named "Bob Fog" in "ru", its page stating "90 characters, the fandom Weather":
      """
      Туман лёг на реку рано утром. Лодки стояли у берега, и рыбаки ждали, когда он уйдёт.
      """
    And the site "sizedb" has the work "sz8" titled "Dew" by the author "sz-eve" named "Eve Dew" in "ru", its page stating "70 characters":
      """
      Роса блестела на траве, и птицы пели в саду; утро было тихим.
      """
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
    When the user looks for the works' duplicates of "sized"
    Then the window of the pair of "sz1" of "sizeda" and "sz3" of "sizedb" of "sized" shows the words of the first and the characters of the second as their sites state them, the others worked out
    And the window of the pair of "sz1" of "sizeda" and "sz8" of "sizedb" of "sized" shows the words of the first and the characters of the second as their sites state them, the others worked out

  Scenario: A size a site tells anew of a work whose page is otherwise the same is the one the list filters by
    Given the site "sizeda" has the work "sz9" titled "Mist" by the author "sz-fay" named "Fay Mist", its page stating "200 words"
    And the background has run
    Then the works of "sized" of 100 to 300 words of "sizeda" list the work "sz9"
    When the site "sizeda" tells the work "sz9" titled "Mist" anew, its page stating "400 words"
    Then the works of "sized" of 300 to 500 words of "sizeda" list the work "sz9"
    And the works of "sized" of 100 to 300 words of "sizeda" list no work "sz9"

  Scenario: The words to a character of one example: the size a site does not state worked out by its ratio
    Given the site "sizesa" has the work "z1" titled "The Long Road", its page stating "900 words"
    And the site "sizesa" gives the text of the work "z1": the word "слово" 1000 times
    And the site "sizesb" has the work "z2" titled "The Short Road", its page stating "6000 characters"
    When the background has run
    Then the text of the work "z1" of "sizesa" is counted 1000 words of 6000 characters
    And the window of the pair of "z1" of "sizesa" and "z2" of "sizesb" of "sizes" shows the first of 900 words stated and 5300 to 5500 characters worked out
    And the window of the pair of "z1" of "sizesa" and "z2" of "sizesb" of "sizes" shows the second of 6000 characters stated and 950 to 1050 words worked out
    When the user says the work "z1" of "sizesa" and the work "z2" of "sizesb" of "sizes" are different
    And the user looks for the works' duplicates of "sizes"
    Then the pair of "z1" of "sizesa" and "z2" of "sizesb" of "sizes" is kept with 900 words of the first and 950 to 1050 of the second
    When the site "sizesa" gives the text of the work "z1": the word "слово" 1 time
    Then the text of the work "z1" of "sizesa" is counted 1 word of 5 characters
