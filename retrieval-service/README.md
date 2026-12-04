# Retrieval service

The Python retrieval service extracts and cleans PDF text, splits it into chunks,
and combines BM25 and vector search. A gRPC endpoint returns the most relevant
chunks; a separate answer module and experiment script use Gemini to generate
answers with page citations.

## Setup

Use Python 3.12 and [uv](https://docs.astral.sh/uv/). Start PostgreSQL with the
pgvector extension available, and set the following in the environment or `.env`:

```dotenv
GEMINI_API_KEY=your-key
NSE_RAG_DSN=postgresql://admin:admin@localhost:5433/nserag
CATALOG_DSN=postgresql://admin:admin@localhost:5433/nsecatalog
RETRIEVAL_PORT=50051
```

`NSE_RAG_DSN` defaults to the value shown. The database user needs permission
to create the `vector` extension and the tables and indexes on first ingestion.
The gRPC port defaults to 50051. Start the server with:

```sh
uv sync
uv run python -m retrieval_service.server
```

The worker polls `nsecatalog` for `FETCHED` documents stored in `document_files`. It verifies each PDF's hash, extracts and embeds its chunks, stores them in the retrieval database, and updates the catalogue status. Failed documents remain `FAILED` until explicitly reset to `FETCHED`. The server exposes retrieval, grounded answers, health checking and reflection. BM25 indexes are cached per document and invalidated when a document is re-indexed. API keys are required for Gemini embeddings and answers.

## Scripts

Run these from the retrieval-service directory with `uv run python scripts/<name>.py`:

- `ingest.py` extracts, cleans, chunks, embeds, and stores the sample report.
- `check_db.py` checks the connection and creates the schema if needed.
- `bench_extract.py`, `bench_chunk.py`, and `find_repeats.py` inspect extraction,
  chunk sizes, and repeated page text.
- `try_search.py` explores BM25; `try_embed.py`, `try_vector_search.py`, and
  `try_hybrid.py` explore embeddings and retrieval. `try_hybrid.py` caches
  vectors in `data/vectors.npy`; remove the cache when its source or chunking changes.
- `try_answer.py` reads an ingested document from Postgres and generates cited
  answers for sample questions. Embedding and answer experiments make Gemini API calls.

`scripts/gen_proto.sh` regenerates Python gRPC bindings from the shared contract.

## Checks

```sh
uv run pytest
uv run pytest --doctest-modules src/retrieval_service
uv run ruff check src scripts
```

## Automatic SEC ingestion

The worker polls the catalogue for SEC HTML and plain-text filings as well as PDFs. It verifies the SHA-256 document ID, extracts text, generates embeddings, and stores chunks for hybrid BM25 and vector retrieval. It marks each filing `INGESTED` or `FAILED`. SEC HTML and text do not provide reliable PDF page numbers, so their citations use page `0`. Restart the Python server to load worker changes.

The Java service must run its Flyway migrations first, creating `sec_filing_files` in the catalogue. A Gemini API key and the configured PostgreSQL databases are required for actual ingestion.
