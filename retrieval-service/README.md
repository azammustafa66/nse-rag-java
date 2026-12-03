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
RETRIEVAL_PORT=50051
```

`NSE_RAG_DSN` defaults to the value shown. The database user needs permission
to create the `vector` extension and the tables and indexes on first ingestion.
The gRPC port defaults to 50051. Install dependencies and ingest the sample PDF:

```sh
uv sync
uv run python scripts/ingest.py
uv run python -m retrieval_service.server
```

The ingestion script uses the PDF path and document ID in `scripts/common.py`.
Adjust them to match your report. It skips a document when chunks with that ID
already exist; it does not automatically replace an earlier ingestion. The server
exposes `Retrieval/Retrieve`, gRPC health checking and reflection. The contract is
in [`../proto/retrieval.proto`](../proto/retrieval.proto). Retrieval requires
stored chunks and calls Gemini for query embeddings. The in-memory BM25 index is
cached per document for the lifetime of the server, so restart the server after
changing stored chunks.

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
