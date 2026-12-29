ALTER TABLE site ADD COLUMN alert_level VARCHAR(20) NOT NULL DEFAULT 'DANGER';

CREATE TABLE risk_forecast (
    site_id       BIGINT           NOT NULL REFERENCES site (id) ON DELETE CASCADE,
    forecast_hour TIMESTAMPTZ      NOT NULL,
    temperature_c DOUBLE PRECISION NOT NULL,
    humidity      DOUBLE PRECISION NOT NULL,
    heat_index_c  DOUBLE PRECISION NOT NULL,
    level         VARCHAR(20)      NOT NULL,
    rule_version  INTEGER          NOT NULL,
    updated_at    TIMESTAMPTZ      NOT NULL,
    PRIMARY KEY (site_id, forecast_hour)
);
