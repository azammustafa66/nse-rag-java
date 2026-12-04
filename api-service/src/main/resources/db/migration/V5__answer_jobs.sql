CREATE TABLE answer_jobs (
    job_id VARCHAR(36) PRIMARY KEY,
    symbol VARCHAR(20) NOT NULL,
    from_year INTEGER NOT NULL,
    to_year INTEGER NOT NULL,
    question TEXT NOT NULL,
    status VARCHAR(24) NOT NULL,
    total_reports INTEGER NOT NULL DEFAULT 0,
    downloaded_reports INTEGER NOT NULL DEFAULT 0,
    ingested_reports INTEGER NOT NULL DEFAULT 0,
    cached_reports INTEGER NOT NULL DEFAULT 0,
    downloads_finished_at TIMESTAMPTZ,
    ingestion_finished_at TIMESTAMPTZ,
    message TEXT,
    answer_json TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
