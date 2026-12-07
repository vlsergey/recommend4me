Feature: The manner of a work's text: the top of its words, of its author's, of its language
  Every site's item's own text is counted — two versions of one work are two texts —, its thousand most frequent words
  kept by their hashes — no dictionary, no word fitted on every text — with the language of the work, of one not known
  yet too; a work is read by the top of the first of its items it is shown by that has one. The top of an author is the
  sum of their works', kept on the normalized author; the top of a language is made of the counts of its items' words,
  changed as an item's top is. The
  model reads of a work the shifts of its top, its author's and its series' from the language's, over the language's
  first hundred words — a word the author has not, which the language uses more than the least of theirs, shifted
  down. With every top, what its text is made of: its words, its characters and of them the letters, the punctuation,
  the spaces, the line breaks and the rest; an author's of their works' texts together, kept on the normalized author
  beside the top. Of a content type of its own and its site ("worded"): its languages of these
  works alone.

  Scenario: A work's top, its author's, its language's, and what the model reads of them
    Given the work "mw1" by the author "mw-ann" in "ru", its text:
      """
      Она шла словно во сне, и вдруг остановилась. Потом она снова пошла, и снова остановилась.

      Он ждал её у ворот, и она пришла. Потом они пошли вместе, и было тихо.
      """
    And the work "mw2" by the author "mw-ann" in "ru", its text:
      """
      Она смотрела словно сквозь него и молчала. Потом она снова улыбнулась, и он понял.
      """
    And the work "mw3" by the author "mw-bob" in "ru", its text:
      """
      Дождь шёл весь день. Город был серым, улицы пустыми, и никто не выходил из домов.
      """
    Then the work "mw1" has the top of the words of its own text in "ru"
    And the work "mw1" has the counts of what its own text is made of
    And the author "mw-ann" has the top of the words of their works "mw1, mw2"
    And the author "mw-ann" has the counts of what the texts of their works "mw1, mw2" are made of
    And the language "ru" has the top of the words of the works "mw1, mw2, mw3"
    And the model reads of the work "mw1" the shifts of its top and of its author's "mw-ann" from "ru"
    And of the author "mw-bob" in "ru" the words they have not are shifted as the language uses them
    When the text of the work "mw2" becomes:
      """
      Она бежала и бежала, и не могла остановиться.
      """
    Then the work "mw2" has the top of the words of its own text in "ru"
    And the work "mw2" has the counts of what its own text is made of
    And the author "mw-ann" has the top of the words of their works "mw1, mw2"
    And the author "mw-ann" has the counts of what the texts of their works "mw1, mw2" are made of
    And the language "ru" has the top of the words of the works "mw1, mw2, mw3"

  Scenario: Of a work of two authors the model reads their tops summed; an author's top of many words the most frequent
    Given the work "mw4" by the authors "mw-cid, mw-dee" in "ru", a text of 1200 words of its own
    And the work "mw5" by the authors "mw-cid" in "ru", a text of 1200 words of its own
    And the work "mw6" by the authors "mw-cid" in "ru", a text of 1200 words of its own
    Then the author "mw-cid" has a top as long as a top is of the words of their works "mw4, mw5, mw6"
    And the model reads of the work "mw4" the shifts of its authors' "mw-cid, mw-dee" tops summed from "ru"

  Scenario: Two versions of one work keep a top each; the model reads the work by the top of the item it is shown by
    Given the work "mw7" by the author "mw-eve" in "ru", its text:
      """
      Ветер гнал листья по пустой дороге, и старик шёл медленно, опираясь на палку.

      Он остановился у моста и долго смотрел на реку, где плыли лодки и кричали чайки.
      """
    And the work "mw8" by the author "mw-eve" in "ru", its text:
      """
      Ветер гнал листья по дороге, и старый человек шёл не спеша.
      """
    When the user says the work "mw7" of "wordeda" and the work "mw8" of "wordeda" of "worded" are one work
    Then the work "mw7" has the top of the words of its own text in "ru"
    And the work "mw8" has the top of the words of its own text in "ru"
    And the model reads of the work "mw8" the shifts of the top of the item it is shown by from "ru"

  Scenario: A text of a language not known yet has its top all the same
    Given the work "mw9" by the author "mw-fay" of no language known, its text:
      """
      Утро было холодным, и туман лежал над полем до самого полудня.
      """
    Then the work "mw9" has the top of the words of its own text of no language
