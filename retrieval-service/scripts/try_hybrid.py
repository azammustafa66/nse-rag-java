"""Explore hybrid search over an annual report."""

import math
import os

import numpy as np
from common import ROOT, load_chunks
from dotenv import load_dotenv
from google import genai

from retrieval_service.bm25 import build_index, search
from retrieval_service.fusion import rrf

VECFILE = ROOT / 'data' / 'vectors.npy'

DEPTH = 30  # how many results each method contributes


def embed(texts: list[str]) -> list[list[float]]:
	"""Request embeddings in batches."""
	out = []
	for i in range(0, len(texts), 50):
		result = client.models.embed_content(
			model='gemini-embedding-001',
			contents=texts[i : i + 50],
			config={'output_dimensionality': 1536},
		)
		out.extend(e.values for e in result.embeddings)
	return out


def cosine(a: list[float], b: list[float]):
	"""Calculate cosine similarity between two vectors."""
	dot = sum(x * y for x, y in zip(a, b))
	norm_a = math.sqrt(sum(x**2 for x in a))
	norm_b = math.sqrt(sum(x**2 for x in b))

	return dot / (norm_a * norm_b)


if __name__ == '__main__':
	load_dotenv()
	client = genai.Client(api_key=os.environ['GEMINI_API_KEY'])
	chunks = load_chunks()
	by_id = {c.chunk_id: c for c in chunks}  # chunk_id -> Chunk, for printing later
	index = build_index(chunks)

	# Reuse saved vectors if present. DELETE data/vectors.npy whenever you change chunking!
	if VECFILE.exists():
		vectors = np.load(VECFILE).tolist()
		print(f'loaded {len(vectors)} cached vectors')
	else:
		print('embedding (takes a couple of minutes)...')
		vectors = embed([c.text for c in chunks])
		VECFILE.parent.mkdir(parents=True, exist_ok=True)
		np.save(VECFILE, np.array(vectors, dtype='float32'))

	def show(label, ids):
		print(f'  {label}')
		for cid in ids[:3]:
			c = by_id[cid]
			print(f'     p{c.page:<4d} {" ".join(c.text.split())[:95]}')

	for query in ['total revenue fiscal 2026', 'Michael Gibbs cybersecurity', 'carbon neutral']:
		bm25_ids = [c.chunk_id for c, _ in search(index, query, top_k=DEPTH)]

		qv = embed([query])[0]
		scored = sorted(zip((cosine(qv, v) for v in vectors), chunks), key=lambda x: -x[0])
		vec_ids = [c.chunk_id for _, c in scored[:DEPTH]]

		fused_ids = [cid for cid, _ in rrf([bm25_ids, vec_ids])]

		print(f'\n{"=" * 70}\n=== {query}\n{"=" * 70}')
		show('BM25:', bm25_ids)
		show('VECTOR:', vec_ids)
		show('RRF:', fused_ids)
