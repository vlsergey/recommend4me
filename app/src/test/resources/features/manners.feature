@ci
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
  beside the top. The search of the duplicates compares two works of one language - of a work of none known, the one
  it shares the most of its words with - by how alike the shifts of their
  own tops from the language's are, and the window of the pair shows it; the explanation of a work's expected grade
  tells what its manner and its authors' move it by. Of a content type of its own and its site ("worded"): its
  languages of these works alone, the grades a scenario gives its works taken back after it.

  Scenario: Word statistics follow the chapters and language, then the works of each author and series
    Given the work "mw11" by the author "mw-ira" in "ru", its text:
      """
      Дождь шёл весь день.
      """
    And the work "mw12" by the author "mw-max" in "ru", its text:
      """
      Город был серым.
      """
    When the user says of the pairs of works of "worded":
      | first           | second          | word   |
      | mw11 of wordeda | mw12 of wordeda | SERIES |
    Then work "mw11" in "ru" has 4 words, its author "mw-ira" has 4 and its series has 7
    When the work "mw11" of "wordeda" has the chapters:
      """
      Дождь шёл весь день и ночь.
      """
    Then work "mw11" in "ru" has 6 words, its author "mw-ira" has 6 and its series has 9
    And work "mw12" in "ru" has 3 words, its author "mw-max" has 3 and its series has 9
    When the user sets the language of the worded work "mw11" to "uk"
    Then work "mw11" in "uk" has 6 words, its author "mw-ira" has 6 and its series has 9
    And only the work and language statistics ran again on the tasks page
    When the user says of the pairs of authors:
      | first             | second            | word |
      | mw-ira of wordeda | mw-max of wordeda | SAME |
    Then work "mw11" in "uk" has 6 words, its author "mw-ira" has 9 and its series has 9
    When the user takes the author "mw-max" of "wordeda" out of its author
    And the background has run
    Then work "mw11" in "uk" has 6 words, its author "mw-ira" has 6 and its series has 9
    And work "mw12" in "ru" has 3 words, its author "mw-max" has 3 and its series has 9
    Given the work "mw13" by the author "mw-lee" in "ru", its text:
      """
      Было тихо.
      """
    When the user says of the pairs of works of "worded":
      | first           | second          | word   |
      | mw12 of wordeda | mw13 of wordeda | SERIES |
    Then work "mw11" in "uk" has 6 words, its author "mw-ira" has 6 and its series has 11
    When the user leaves the worded work "mw13" outside the series
    Then work "mw11" in "uk" has 6 words, its author "mw-ira" has 6 and its series has 9

  Scenario: A work's top, its author's, its language's: the window of a pair compares them, the model reads them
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
    Then the pair of works "mw1 of wordeda" and "mw2 of wordeda" of "worded" shows side by side:
      | field  | compared by |
      | manner | manner      |
    When the user grades the works "mw1, mw2" of "wordeda" 5
    And the user grades the works "mw3" of "wordeda" 1
    And the user has the model of the grades of "worded" fitted
    Then the explanation of the work "mw1" of "wordeda" tells what its manner and its authors' move it by
    And the user takes back the grades of the works "mw1, mw2, mw3" of "wordeda"
    # The text of a work changed: its top made anew, and the language's and its author's with it
    When the work "mw2" of "wordeda" has the chapters:
      """
      Она бежала и бежала, и не могла остановиться.
      """
    Then the pair of works "mw1 of wordeda" and "mw2 of wordeda" of "worded" shows its manner other than before

  Scenario: Of a work of two authors the model reads their tops summed; a top of many words the most frequent
    Given the work "mw4" by the authors "mw-cid, mw-dee" in "ru", a text of 1200 words of its own
    And the work "mw5" by the authors "mw-cid" in "ru", a text of 1200 words of its own
    And the work "mw6" by the authors "mw-cid" in "ru", a text of 1200 words of its own
    # Of words of their own both: how alike their shifts from the language are moves with the language's top
    Then the pair of works "mw5 of wordeda" and "mw6 of wordeda" of "worded" measures their manner
    When the user grades the works "mw4, mw5" of "wordeda" 5
    And the user grades the works "mw6" of "wordeda" 1
    And the user has the model of the grades of "worded" fitted
    Then the explanation of the work "mw4" of "wordeda" tells what its manner and its authors' move it by
    And the user takes back the grades of the works "mw4, mw5, mw6" of "wordeda"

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
    # Two texts, two tops: compared, not alike
    Then the pair of works "mw7 of wordeda" and "mw8 of wordeda" of "worded" shows side by side:
      | field  | compared by |
      | manner | manner      |
    When the user says the work "mw7" of "wordeda" and the work "mw8" of "wordeda" of "worded" are one work
    And the work "mw13" by the author "mw-ivy" in "ru", its text:
      """
      Лодка стояла у берега, и рыбак чинил сети до самой темноты.
      """
    And the work "mw14" by the author "mw-jon" in "ru", its text:
      """
      В доме пахло хлебом, и дети ждали, когда мать позовёт их к столу.
      """
    And the user grades the works "mw8" of "wordeda" 5
    And the user grades the works "mw13" of "wordeda" 1
    And the user grades the works "mw14" of "wordeda" 3
    And the user has the model of the grades of "worded" fitted
    Then the explanation of the work "mw8" of "wordeda" tells what its manner and its authors' move it by
    And the user takes back the grades of the works "mw8, mw13, mw14" of "wordeda"

  Scenario: A text of a language not known has its top all the same, compared as of the language it shares most with
    Given the work "mw11" by the author "mw-hal" in "ru", its text:
      """
      Утро было тёплым, и солнце стояло над полем до самого вечера.
      """
    And the work "mw12" by the author "mw-fay" of no language known, its text:
      """
      Утро было холодным, и туман лежал над полем до самого полудня.
      """
    Then the pair of works "mw11 of wordeda" and "mw12 of wordeda" of "worded" shows side by side:
      | field  | compared by |
      | manner | manner      |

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
