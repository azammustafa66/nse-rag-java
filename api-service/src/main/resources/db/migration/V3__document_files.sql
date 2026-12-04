CREATE TABLE document_files (
    doc_id TEXT PRIMARY KEY REFERENCES documents(doc_id) ON DELETE CASCADE,
    content BYTEA NOT NULL
);
