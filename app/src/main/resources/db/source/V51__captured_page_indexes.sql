-- The pages kept found by their item and by the time they were taken (#24): an item removed deletes its pages by its
-- number (ItemRepository.remove), the pages read last and those misread are chosen by the time (CapturedPageRepository
-- recent, misread) - each walked every row of the table of the pages' bodies before
CREATE INDEX captured_page_item ON captured_page(item_id);
CREATE INDEX captured_page_captured ON captured_page(captured_at);
