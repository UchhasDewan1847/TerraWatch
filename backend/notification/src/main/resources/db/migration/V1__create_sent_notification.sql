-- Remembers which messages were handled, because RabbitMQ can deliver one twice
CREATE TABLE sent_notification (
    message_id VARCHAR(64) PRIMARY KEY,
    sent_at    TIMESTAMPTZ NOT NULL
);
