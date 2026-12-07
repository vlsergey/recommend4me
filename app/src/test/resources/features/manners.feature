Feature: The manner of a work's text: the top of its words, of its author's, of its language
  Every site's item's own text is counted — two versions of one work are two texts —, its 250 most frequent words
  kept by their hashes — no dictionary, no word fitted on every text — with the language of the work, of one not known
  yet too; a work is read by the top of the first of its items it is shown by that has one. The top of an author is the
  sum of their works', kept on the normalized author; the top of a language is made of the counts of its items' words,
  changed as an item's top is, and keeps a thousand words, the others 250. The
  model reads of a work the shifts of its top, its author's and its series' from the language's, over the language's
  first hundred words — a word the author has not, which the language uses more than the least of theirs, shifted
  down. With every top, what its text is made of: its words, its characters and of them the letters, the punctuation,
  the spaces, the line breaks and the rest; an author's of their works' texts together, kept on the normalized author
  beside the top. The search of the duplicates compares two works of one language by how alike the shifts of their
  own tops from the language's are, and the window of the pair shows it. Of a content type of its own and its site
  ("worded"): its languages of these works alone.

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
    Then the manners of the texts are:
      | manner                   | of                | made of                 | in |
      | the top of its words     | the work mw1      | its own text            | ru |
      | what its text is made of | the work mw1      | its own text            |    |
      | the top of its words     | the author mw-ann | the works mw1, mw2      |    |
      | what its text is made of | the author mw-ann | the works mw1, mw2      |    |
      | the top of its words     | the language ru   | the works mw1, mw2, mw3 |    |
    And the model reads of every work the shifts of its own top and its authors' from its language:
      | work | authors | language |
      | mw1  | mw-ann  | ru       |
    And of the author "mw-bob" in "ru" the words they have not are shifted as the language uses them
    When the work "mw2" of "wordeda" has the chapters:
      """
      Она бежала и бежала, и не могла остановиться.
      """
    Then the manners of the texts are:
      | manner                   | of                | made of                 | in |
      | the top of its words     | the work mw2      | its own text            | ru |
      | what its text is made of | the work mw2      | its own text            |    |
      | the top of its words     | the author mw-ann | the works mw1, mw2      |    |
      | what its text is made of | the author mw-ann | the works mw1, mw2      |    |
      | the top of its words     | the language ru   | the works mw1, mw2, mw3 |    |

  Scenario: Of a work of two authors the model reads their tops summed; a top of many words the most frequent
    Given the work "mw4" by the authors "mw-cid, mw-dee" in "ru", a text of 1200 words of its own
    And the work "mw5" by the authors "mw-cid" in "ru", a text of 1200 words of its own
    And the work "mw6" by the authors "mw-cid" in "ru", a text of 1200 words of its own
    Then the manners of the texts are:
      | manner                    | of                | made of                 |
      | a top as long as a top is | the work mw5      | its own text            |
      | a top as long as a top is | the author mw-cid | the works mw4, mw5, mw6 |
    And the model reads of every work the shifts of its own top and its authors' from its language:
      | work | authors        | language |
      | mw4  | mw-cid, mw-dee | ru       |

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
    Then the manners of the texts are:
      | manner               | of           | made of      | in |
      | the top of its words | the work mw7 | its own text | ru |
      | the top of its words | the work mw8 | its own text | ru |
    And the model reads of the work "mw8" the shifts of the top of the item it is shown by from "ru"

  Scenario: A text of a language not known yet has its top all the same
    Given the work "mw9" by the author "mw-fay" of no language known, its text:
      """
      Утро было холодным, и туман лежал над полем до самого полудня.
      """
    Then the manners of the texts are:
      | manner               | of           | made of      | in   |
      | the top of its words | the work mw9 | its own text | none |

  Scenario: Two works of one language are compared by their manners as their duplicates are looked for
    Given the work "mw9" by the author "mw-fay" in "ru", its text:
      """
      Она шла по берегу и думала о доме. Потом она снова думала о доме, и снова шла по берегу.
      """
    And the work "mw10" by the author "mw-gus" in "ru", its text:
      """
      Он стоял у окна и смотрел на снег. Снег шёл весь вечер, и он смотрел, и молчал.
      """
    When the user looks for the duplicates of the works of "worded"
    Then the pair of works "mw9 of wordeda" and "mw10 of wordeda" of "worded" shows side by side:
      | field  | compared by |
      | manner | manner      |
