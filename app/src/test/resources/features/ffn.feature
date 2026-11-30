Feature: FanFiction.Net read of the pages the extension sends
  FanFiction.Net is read in the user's browser alone: the extension sends every page of it the user opens — a list of
  works, a story's chapter, its reviews — and the application keeps what the page says of its works.

  Scenario: A fandom's list of works gives every work of it, with the link to its page
    When the extension sends the page "https://www.fanfiction.net/book/Harry-Potter/" saved as "source-ffn/pages/list.html"
    Then the work "14580148" of "ffn" is titled "Harry Potter: I Became Harry's Uncle"
    And the work "14580148" of "ffn" links to its page "https://www.fanfiction.net/s/14580148/1/"

  Scenario: A story's reviews are kept once the story is known, each by its reader
    Given the extension sends the page "https://www.fanfiction.net/s/14597463/2/Time-After-Time" saved as "source-ffn/pages/story.html"
    When the extension sends the page "https://www.fanfiction.net/r/14597463/" saved as "source-ffn/pages/reviews.html"
    Then the work "14597463" of "ffn" is titled "Time After Time"
    And the work "14597463" of "ffn" has 8 reviews, the review "300716887" by "Reader 1"
