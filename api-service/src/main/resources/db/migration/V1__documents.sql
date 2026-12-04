CREATE TABLE documents (
    doc_id VARCHAR(64) PRIMARY KEY,
    symbol VARCHAR(64),
    fiscal_year INTEGER,
    filing_id VARCHAR(255),
    published_at TIMESTAMP,
    object_key TEXT NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('FETCHED', 'INGESTED', 'FAILED')),
    CONSTRAINT documents_filing_unique UNIQUE (symbol, fiscal_year, published_at)
);
