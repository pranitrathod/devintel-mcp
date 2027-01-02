CREATE TABLE IF NOT EXISTS gateway_samples (
    slot INT PRIMARY KEY,
    observed_ms BIGINT NOT NULL,
    operation VARCHAR(32) NOT NULL,
    status_code INT NOT NULL,
    elapsed_us BIGINT NOT NULL
);
CREATE INDEX IF NOT EXISTS gateway_sample_window ON gateway_samples(observed_ms);

CREATE TABLE IF NOT EXISTS lab_runs (
    id UUID PRIMARY KEY, recorded_at BIGINT NOT NULL, result_json CLOB NOT NULL
);
CREATE TABLE IF NOT EXISTS lab_samples (
    run_id UUID REFERENCES lab_runs(id) ON DELETE CASCADE,
    service VARCHAR(32) NOT NULL, observed_ms BIGINT NOT NULL,
    status_code INT NOT NULL, elapsed_us BIGINT NOT NULL
);
CREATE INDEX IF NOT EXISTS lab_window ON lab_samples(observed_ms);
