"""Postgres + pgvector storage for chunks and their embeddings."""

import os
from dataclasses import dataclass
from pathlib import Path

import numpy as np
import psycopg
from dotenv import load_dotenv
from pgvector.psycopg import register_vector
from psycopg_pool import ConnectionPool

from retrieval_service.chunking import Chunk

load_dotenv()
DSN = os.environ.get('NSE_RAG_DSN', 'postgresql://admin:admin@localhost:5433/nserag')
SCHEMA_PATH = Path(__file__).resolve().parent / 'sql' / 'schema.sql'


@dataclass(frozen=True)
class Hit:
	"""A chunk and how close it was to the query."""

	chunk: Chunk
	similarity: float


def connect() -> psycopg.Connection:
	"""Open a connection with the pgvector type registered.

	register_vector teaches psycopg how to send a numpy array as a
	pgvector value and read one back. Skip it and every insert fails
	with "cannot adapt type ndarray".
	"""
	conn = psycopg.connect(DSN)
	conn.execute('CREATE EXTENSION IF NOT EXISTS vector')
	conn.commit()
	register_vector(conn)
	return conn


def make_pool(min_size: int = 1, max_size: int = 8) -> ConnectionPool:
	"""A pool whose connections all have the pgvector type registered.

	ConnectionPool opens its own connections, so the register_vector call
	in connect() never runs for them. Without this, inserting or querying
	a vector fails with "cannot adapt type 'ndarray'".
	"""
	return ConnectionPool(
		DSN,
		min_size=min_size,
		max_size=max_size,
		configure=register_vector,
		open=True,
	)


def create_schema(conn: psycopg.Connection) -> None:
	"""Create the pgvector extension, chunks table, and indexes if missing.

	Example:
	    with connect() as conn:
	        create_schema(conn)
	"""
	sql = SCHEMA_PATH.read_text()
	conn.execute(sql)  # type: ignore
	conn.commit()


def upsert_chunks(conn: psycopg.Connection, chunks: list[Chunk], vectors: np.ndarray) -> int:
	"""Write one row per chunk. Returns rows written.

	chunks[i] must be the embedding in vectors[i] — same order, same
	length. Assert that before writing. A silent misalignment here
	means every page citation in the system points at the wrong page,
	and nothing downstream will tell you.

	ON CONFLICT (chunk_id) DO UPDATE, so re-running ingestion after a
	chunking change overwrites instead of raising a duplicate key.
	"""
	assert len(chunks) == len(vectors)
	rows = [
		(c.chunk_id, c.doc_id, c.page, c.index, c.text, v)
		for c, v in zip(chunks, vectors, strict=True)
	]
	with conn.cursor() as cur:
		cur.executemany(
			'INSERT INTO chunks (chunk_id, doc_id, page, chunk_index, text, embedding) '
			'VALUES (%s,%s,%s,%s,%s,%s) '
			'ON CONFLICT (chunk_id) DO UPDATE SET '
			'text = EXCLUDED.text, embedding = EXCLUDED.embedding',
			rows,
		)

	conn.commit()
	return len(rows)


def count_chunks(conn: psycopg.Connection, doc_id: str) -> int:
	"""Count chunks stored for a document, for example `count_chunks(conn, doc_id)`."""
	row = conn.execute('SELECT count(*) FROM chunks WHERE doc_id = %s', (doc_id,)).fetchone()
	return row[0] if row else 0


def load_chunks(conn: psycopg.Connection, doc_id: str) -> list[Chunk]:
	"""Every chunk for a document, ordered by page then chunk_index.

	BM25 needs the whole corpus in memory to compute IDF, so this is a
	full read, not a search. The ORDER BY matters: it makes the index
	you build reproducible across runs.
	"""
	rows = conn.execute(
		'SELECT doc_id, page, chunk_index, text FROM chunks WHERE doc_id = %s ORDER BY page, chunk_index',
		(doc_id,),
	).fetchall()

	return [Chunk(doc, page, index, text) for doc, page, index, text in rows]


def search_vectors(
	conn: psycopg.Connection, doc_id: str, query: np.ndarray, top_k: int
) -> list[Hit]:
	"""Nearest chunks to the query vector.

	<=> is cosine DISTANCE, so smaller is closer — ORDER BY ascending,
	the opposite of your numpy version's descending sort. Convert with
	similarity = 1 - distance to get numbers that read the same way.
	"""
	rows = conn.execute(
		'SELECT doc_id, page, chunk_index, text, '
		'       embedding <=> %s AS distance '
		'FROM chunks '
		'WHERE doc_id = %s '
		'ORDER BY distance '
		'LIMIT %s',
		(query, doc_id, top_k),
	).fetchall()

	return [
		Hit(Chunk(doc, page, index, text), 1.0 - distance)
		for doc, page, index, text, distance in rows
	]
