ALTER TABLE documents
    ALTER COLUMN doc_id TYPE TEXT,
    ALTER COLUMN symbol TYPE TEXT,
    ALTER COLUMN symbol SET NOT NULL,
    ALTER COLUMN fiscal_year TYPE TEXT USING fiscal_year::TEXT,
    ALTER COLUMN fiscal_year SET NOT NULL,
    ALTER COLUMN filing_id TYPE TEXT,
    ALTER COLUMN published_at TYPE TIMESTAMPTZ USING published_at AT TIME ZONE 'Asia/Kolkata',
    ALTER COLUMN object_key DROP NOT NULL,
    ALTER COLUMN status TYPE TEXT;

ALTER TABLE documents
    ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT now();

CREATE INDEX documents_symbol_year_idx ON documents (symbol, fiscal_year);
