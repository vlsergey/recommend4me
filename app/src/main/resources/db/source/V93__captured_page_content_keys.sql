-- The site's keys for the information its parser can recover from this address and HTML.
-- A page whose coverage is unknown must be kept. V94 reads the HTML already in RocksDB.
ALTER TABLE captured_page ADD content_keys VARCHAR ARRAY;
