-- The ids of sites and alerts come from the core service. A database can only check
-- references inside itself, so there are no foreign keys to them.

-- One run for each site and day. The score says how well the model did in a test year
CREATE TABLE prediction_run (
    site_id         BIGINT      NOT NULL,
    first_hour      TIMESTAMPTZ NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL,
    problem         VARCHAR(300), -- why there is no prediction
    test_days       INTEGER,
    model_error     DOUBLE PRECISION,
    yesterday_error DOUBLE PRECISION,
    usual_error     DOUBLE PRECISION,
    inside_range    DOUBLE PRECISION,
    PRIMARY KEY (site_id, first_hour)
);

CREATE TABLE prediction_hour (
    site_id       BIGINT           NOT NULL,
    first_hour    TIMESTAMPTZ      NOT NULL,
    hour          TIMESTAMPTZ      NOT NULL,
    temperature_c DOUBLE PRECISION NOT NULL,
    low_c         DOUBLE PRECISION NOT NULL,
    high_c        DOUBLE PRECISION NOT NULL,
    yesterday_c   DOUBLE PRECISION NOT NULL, -- the simple guess to beat
    PRIMARY KEY (site_id, first_hour, hour),
    FOREIGN KEY (site_id, first_hour) REFERENCES prediction_run (site_id, first_hour) ON DELETE CASCADE
);

CREATE EXTENSION IF NOT EXISTS vector;

-- Filled by Spring AI, which expects these column names. There is no index on the
-- vectors on purpose: with a few dozen rows, comparing all of them is fast and exact.
CREATE TABLE guidance_passage (
    id        UUID PRIMARY KEY,
    content   TEXT        NOT NULL,
    metadata  JSONB       NOT NULL,
    embedding VECTOR(384) NOT NULL
);

-- Messages written by AI. An alert without a row uses the fixed text
CREATE TABLE alert_message (
    alert_id     BIGINT PRIMARY KEY,
    level        VARCHAR(20)   NOT NULL, -- with the next columns: what the message was written for
    feels_like_c BIGINT        NOT NULL,
    starts_at    TIMESTAMPTZ   NOT NULL,
    ends_at      TIMESTAMPTZ   NOT NULL,
    english      VARCHAR(1000) NOT NULL,
    bangla       VARCHAR(1000) NOT NULL,
    model        VARCHAR(100)  NOT NULL,
    created_at   TIMESTAMPTZ   NOT NULL
);
