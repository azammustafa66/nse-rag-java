"""PDF -> chunks -> embeddings -> Postgres. Run once per document.

uv run python scripts/ingest.py
"""

import os

from common import DOC_ID, load_chunks
from google import genai

from retrieval_service import store
from retrieval_service.embedding import DOCUMENT, embed


def main() -> None:
	"""Ingest the sample report if it is not already in the database."""
	conn = store.connect()
	try:
		store.create_schema(conn)
		count = store.count_chunks(conn, DOC_ID)
		if count:
			print(f'{DOC_ID} already has {count} chunks; skipping ingestion')
			return

		chunks = load_chunks()
		if not chunks:
			print('no chunks found; nothing written')
			return
		vectors = embed(
			genai.Client(api_key=os.environ['GEMINI_API_KEY']), [c.text for c in chunks], DOCUMENT
		)
		written = store.upsert_chunks(conn, chunks, vectors)
		print(f'wrote {written} chunks')
	finally:
		conn.close()


if __name__ == '__main__':
	main()
