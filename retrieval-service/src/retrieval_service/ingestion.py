"""Consume downloaded PDF and SEC filings and index them for retrieval."""

import hashlib
import logging
import os
import tempfile
import threading
from pathlib import Path

import psycopg
from google import genai

from retrieval_service import store
from retrieval_service.chunking import chunk_page
from retrieval_service.cleaning import clean_page, find_boilerplate
from retrieval_service.embedding import DOCUMENT, embed
from retrieval_service.extraction import extract_pages, extract_sec_text

log = logging.getLogger(__name__)
CATALOG_DSN = os.environ.get('CATALOG_DSN', 'postgresql://admin:admin@localhost:5433/nsecatalog')


def index_pdf(doc_id: str, content: bytes, client: genai.Client, pool) -> int:
	"""Validate and index one PDF; existing chunks are replaced for the same hash."""
	if hashlib.sha256(content).hexdigest() != doc_id:
		raise ValueError('PDF content does not match its document hash')
	with tempfile.TemporaryDirectory(prefix='nse-ingest-') as directory:
		path = Path(directory) / 'report.pdf'
		path.write_bytes(content)
		pages = extract_pages(str(path))
	boilerplate = find_boilerplate(pages)
	pages = [clean_page(page, boilerplate) for page in pages]
	return _index_pages(doc_id, pages, client, pool)


def index_sec(doc_id: str, content: bytes, media_type: str, client: genai.Client, pool) -> int:
	"""Validate and index an SEC filing, using page zero for unpaginated sources."""
	if hashlib.sha256(content).hexdigest() != doc_id:
		raise ValueError('SEC content does not match its document hash')
	return _index_pages(doc_id, extract_sec_text(content, media_type), client, pool)


def _index_pages(doc_id, pages, client, pool) -> int:
	chunks = [chunk for page in pages for chunk in chunk_page(doc_id, page)]
	if not chunks:
		raise ValueError('Document has no extractable text')
	vectors = embed(client, [chunk.text for chunk in chunks], DOCUMENT)
	with pool.connection() as conn:
		conn.execute('DELETE FROM chunks WHERE doc_id = %s', (doc_id,))
		store.upsert_chunks(conn, chunks, vectors)
	return len(chunks)


def process_one(client: genai.Client, pool, catalog_dsn: str = CATALOG_DSN, on_index=None) -> bool:
	"""Claim one pending document with a database lock and update its status."""
	with psycopg.connect(catalog_dsn) as conn:
		row = conn.execute(
			"SELECT d.doc_id, COALESCE(s.content, f.content), s.media_type "
			"FROM documents d LEFT JOIN document_files f ON f.doc_id = d.doc_id "
			"LEFT JOIN sec_filing_files s ON s.doc_id = d.doc_id "
			"WHERE d.status = 'FETCHED' AND (s.doc_id IS NOT NULL OR f.doc_id IS NOT NULL) "
			"ORDER BY d.created_at "
			"FOR UPDATE OF d SKIP LOCKED LIMIT 1"
		).fetchone()
		if row is None:
			return False
		doc_id, content, media_type = row
		try:
			count = (index_pdf(doc_id, bytes(content), client, pool) if media_type is None
					 else index_sec(doc_id, bytes(content), media_type, client, pool))
		except Exception as exc:
			log.exception('Ingestion failed for document %s', doc_id)
			# Avoid persisting provider payloads that could contain sensitive data.
			conn.execute("UPDATE documents SET status = 'FAILED', ingestion_error = %s WHERE doc_id = %s",
			             (f'{type(exc).__name__} {getattr(exc, "code", "")}'.strip(), doc_id))
		else:
			if on_index is not None:
				on_index(doc_id)
			conn.execute("UPDATE documents SET status = 'INGESTED', ingestion_error = NULL WHERE doc_id = %s", (doc_id,))
			log.info('Indexed %s chunks for document %s', count, doc_id)
		return True


def run_worker(stop: threading.Event, client: genai.Client, pool, interval: float = 5, on_index=None) -> None:
	"""Poll until shutdown; transient database connection errors are retried."""
	while not stop.is_set():
		try:
			if process_one(client, pool, on_index=on_index):
				continue
		except Exception:
			log.exception('Could not poll catalogue for documents')
		stop.wait(interval)
