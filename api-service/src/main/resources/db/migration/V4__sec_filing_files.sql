-- SEC source documents are retained separately until the retrieval service supports HTML/text.
CREATE TABLE sec_filing_files (
    doc_id TEXT PRIMARY KEY REFERENCES documents(doc_id) ON DELETE CASCADE,
    media_type TEXT NOT NULL,
    content BYTEA NOT NULL
);
