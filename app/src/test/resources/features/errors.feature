Feature: Every error is answered with the key of its words
  The server words nothing for the user: an error it answers is a problem (RFC 9457) whose "code" is the key of its
  words, which the web interface and the extension show in the user's language. No answer of an error is empty, nor a
  bare "HTTP 404" or "HTTP 500" (#65). What is not there yet - a comparison never made, a work of the queue neither to
  come nor done - is no error: it is answered with nothing.

  Scenario: What a request names and is not there is told by what it is
    When the application is asked "/api/types/nosuchtype/model"
    Then it answers 404 with the words "standard:error.noSuchType"
    When the application is asked "/api/items/nosuchsite/1"
    Then it answers 404 with the words "standard:error.noSuchItem"
    When the application is sent '{"mode":"UPDATES"}' to "/api/sources/nosuchsite/job"
    Then it answers 404 with the words "standard:error.noSuchSource"
    When the application is asked "/api/no/such/address"
    Then it answers 404 with the words "standard:error.notFound"

  Scenario: A request itself wrong is told so
    When the application is asked "/api/items/nosuchsite/not-a-number"
    Then it answers 400 with the words "standard:error.badRequest"
    When the application is asked "/api/tasks/task?what=no-such-work"
    Then it answers 400 with the words "standard:error.badRequest"

  Scenario: What is not there yet is answered with nothing
    When the application is asked "/api/tasks/task?what=predictWorks&type=nosuchtype"
    Then it answers 204 with nothing
