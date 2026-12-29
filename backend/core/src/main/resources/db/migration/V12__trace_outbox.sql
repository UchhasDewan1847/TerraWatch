-- Connects a message with the request that caused it
alter table outbox_event add column trace text;
