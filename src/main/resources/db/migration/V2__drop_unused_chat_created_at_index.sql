-- Chat history is paged by the primary key cursor (id < :beforeId ORDER BY id DESC) and replayed by
-- id > :afterId, so no query reads this index; it only added write cost to every message insert.
-- "DROP INDEX ... ON ..." is the form accepted by MySQL (prod) and by H2 in every compatibility mode (local, tests).
DROP INDEX idx_chat_messages_created_at ON chat_messages;
