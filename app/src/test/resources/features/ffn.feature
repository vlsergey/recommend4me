Feature: FanFiction.Net read of the pages the extension sends
  FanFiction.Net is read in the user's browser alone: the extension sends every page of it the user opens — a list of
  works, a story's chapter, its reviews — and the application keeps what the page says of its works.

  Scenario: A fandom's list of works gives every work of it, with the link to its page
    When the extension sends the page "https://www.fanfiction.net/book/Harry-Potter/" saved as "source-ffn/pages/list.html"
    Then the work "14580148" of "ffn" shows:
      | title | Harry Potter: I Became Harry's Uncle     |
      | link  | https://www.fanfiction.net/s/14580148/1/ |

  Scenario: A story's reviews are kept once the story is known, each by its reader
    Given the extension sends the page "https://www.fanfiction.net/s/14597463/2/Time-After-Time" saved as "source-ffn/pages/story.html"
    When the extension sends the page "https://www.fanfiction.net/r/14597463/" saved as "source-ffn/pages/reviews.html"
    Then the work "14597463" of "ffn" shows:
      | title               | Time After Time |
      | reviews             | 8               |
      | review 300716887 by | Reader 1        |

  Scenario: A work in Russian the site keeps misread as windows-1252 is read back in its own alphabet
    The site keeps the works of its early years written in windows-1251 as if their bytes were of windows-1252: the
    title "Обратная сторона медали" shown "Îáðàòíàÿ ñòîðîíà ìåäàëè".
    When the extension sends the page "https://www.fanfiction.net/s/90000001/1/x" saved as "source-ffn/pages/story-misread.html"
    Then the work "90000001" of "ffn" shows:
      | title         | Обратная сторона медали |
      | chapters      | 3                       |
      | first chapter | То, что было            |
    And the site of the work "90000001" of "ffn" says:
      | annotation | Что чувствовал Он, когда Hogwarts стал домом? |

  Scenario: A work in another alphabet the site says is Russian stays as written
    The letters of a Portuguese text are among those a misread Russian one is made of; its work, of no Cyrillic letter,
    is not in a Cyrillic alphabet.
    When the extension sends the page "https://www.fanfiction.net/s/90000002/1/x" saved as "source-ffn/pages/story-portuguese.html"
    Then the work "90000002" of "ffn" shows:
      | title         | Quando a escuridão é uma visão clara |
      | chapters      | 3                                    |
      | first chapter | Capítulo um                          |

  Scenario: A list of works reads back the works the site keeps misread and leaves the others as written
    A list mixes works of every year and language. Of Russian ones the site keeps misread: a summary with a sign
    windows-1252 has no byte of and a word the site keeps right, a title of a misread word among English ones, a title
    of one misread letter among Latin ones. Of the others: a Russian work kept right, one with a German word in its
    title, a French one, a Portuguese one the site says is Russian.
    When the extension sends the page "https://www.fanfiction.net/book/Harry-Potter/?p=7" saved as "source-ffn/pages/list-misread.html"
    Then the work "90000011" of "ffn" shows:
      | title | Свет и Тьма |
    And the site of the work "90000011" of "ffn" says:
      | annotation | Гарри и Драко встречаются вновь — «Ёжик» №2. ♥ Пролог |
    And the work "90000015" of "ffn" shows:
      | title | Сыщик Complete now! |
    And the site of the work "90000015" of "ffn" says:
      | annotation | Slash. ГП/ДМ. Детективная история. |
    And the work "90000016" of "ffn" shows:
      | title | ЕND |
    And the work "90000012" of "ffn" shows:
      | title | Лучший друг |
    And the site of the work "90000012" of "ffn" says:
      | annotation | Обычная история о Hogwarts. |
    And the work "90000017" of "ffn" shows:
      | title | Von Märchen или По мотивам Сказок |
    And the work "90000013" of "ffn" shows:
      | title | Déjà vu |
    And the site of the work "90000013" of "ffn" says:
      | annotation | Café crème à Paris. |
    And the work "90000014" of "ffn" shows:
      | title | Quando a escuridão é uma visão clara |
