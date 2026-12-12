CREATE TABLE IF NOT EXISTS gateway_samples (
    slot INT PRIMARY KEY,
    observed_ms BIGINT NOT NULL,
    operation VARCHAR(32) NOT NULL,
    status_code INT NOT NULL,
    elapsed_us BIGINT NOT NULL
);
CREATE INDEX IF NOT EXISTS gateway_sample_window ON gateway_samples(observed_ms);
