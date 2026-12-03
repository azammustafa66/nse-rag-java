# Retrieval service

Python components for extracting PDF pages, removing repeated page-edge text,
chunking, BM25 search, rank fusion, and generating answers with citations. The
FastAPI app currently exposes `GET /health`.

From this directory, install dependencies with `uv sync` and run the service
with `uv run fastapi dev src/retrieval_service/server.py`. Run checks with
`uv run pytest` and `uv run ruff check src scripts`.

## Exploratory scripts

Run scripts from this directory, for example `uv run python scripts/try_search.py`.
They use the sample PDF path and document ID defined in `scripts/common.py`;
adjust these for a different report. Shared preparation extracts, cleans and
chunks the report before searching.

- `bench_extract.py`, `bench_chunk.py`, and `find_repeats.py` inspect extraction,
  chunk sizes, and repeated page text.
- `try_search.py` runs sample BM25 queries; `basic_bm25.py` contains a small
  word-count helper.
- `try_embed.py`, `try_vector_search.py`, `try_hybrid.py`, and `try_answer.py`
  experiment with Gemini embeddings, vector/hybrid search, and cited answers.
  Set `GEMINI_API_KEY` in the environment or `.env` (see `.env.example`). These
  scripts make API calls. Hybrid and answer experiments cache vectors in `data/`;
  remove the relevant cache if the source document or chunking changes.
