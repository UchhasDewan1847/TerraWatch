-- These tables now live in the databases of the notification and assistant services.
-- What they held is created again, or was only needed for a few days.
DROP TABLE sent_notification;
DROP TABLE alert_message;
DROP TABLE guidance_passage;
DROP TABLE prediction_hour;
DROP TABLE prediction_run;
DROP EXTENSION vector;
