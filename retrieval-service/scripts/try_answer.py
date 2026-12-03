"""End to end: question -> hybrid retrieval -> grounded answer with page citations.

Run from the retrieval-service directory:
    uv run python scripts/try_answer.py
"""

import os

import numpy as np
from common import PDF, ROOT, load_chunks
from dotenv import load_dotenv
from google import genai
from google.genai import types

from retrieval_service.answer import answer_question
from retrieval_service.bm25 import build_index, search
from retrieval_service.chunking import Chunk
from retrieval_service.fusion import rrf

CACHE = ROOT / 'data' / 'vectors.npz'

EMBED_MODEL = 'gemini-embedding-001'
DIMS = 1536
BATCH = 100

TOP_K = 5  # chunks sent to the LLM
CANDIDATES = 10  # chunks each retriever contributes to the fusion

QUESTIONS = [
	'What were consolidated revenues for fiscal 2026?',
	'Who chairs the Cybersecurity Risk Sub-committee?',
	"What is the company's Antarctic research budget?",  # must refuse
	'What was the employee attrition rate?',  # should refuse
]


def embed(client: genai.Client, texts: list[str], task: str) -> np.ndarray:
	"""Embed texts in batches. Returns one row per text, L2-normalised."""
	rows: list[list[float]] = []
	for start in range(0, len(texts), BATCH):
		response = client.models.embed_content(
			model=EMBED_MODEL,
			contents=texts[start : start + BATCH],
			config=types.EmbedContentConfig(
				task_type=task,
				output_dimensionality=DIMS,
			),
		)
		rows.extend(e.values for e in response.embeddings)

	vectors = np.array(rows, dtype=np.float32)
	return vectors / np.linalg.norm(vectors, axis=1, keepdims=True)


def load_or_build_vectors(client: genai.Client, chunks: list[Chunk]) -> np.ndarray:
	"""Embed every chunk, cached on disk so reruns are free."""
	if CACHE.exists():
		cached = np.load(CACHE, allow_pickle=False)
		if len(cached['ids']) == len(chunks):
			print(f'loaded {len(chunks)} cached vectors')
			return cached['vectors']

	print(f'embedding {len(chunks)} chunks...')
	vectors = embed(client, [c.text for c in chunks], 'RETRIEVAL_DOCUMENT')

	CACHE.parent.mkdir(parents=True, exist_ok=True)
	np.savez(CACHE, vectors=vectors, ids=np.array([c.chunk_id for c in chunks]))
	return vectors


def semantic_ranking(
	client: genai.Client, question: str, chunks: list[Chunk], vectors: np.ndarray
) -> list[str]:
	"""Top CANDIDATES chunk ids by cosine similarity to the question."""
	query = embed(client, [question], 'RETRIEVAL_QUERY')[0]
	scores = vectors @ query  # both sides unit length -> dot == cosine
	best = np.argsort(-scores)[:CANDIDATES]
	return [chunks[i].chunk_id for i in best]


def main() -> None:
	"""Run the sample questions through hybrid retrieval and answer generation."""
	load_dotenv()
	client = genai.Client(api_key=os.environ['GEMINI_API_KEY'])

	chunks = load_chunks(PDF, doc_id='infosys-fy26')
	print(f'{len(chunks)} chunks')

	index = build_index(chunks)
	vectors = load_or_build_vectors(client, chunks)
	by_id = {c.chunk_id: c for c in chunks}

	for question in QUESTIONS:
		lexical = [c.chunk_id for c, _ in search(index, question, top_k=CANDIDATES)]
		semantic = semantic_ranking(client, question, chunks, vectors)
		fused = rrf([lexical, semantic])
		hits = [by_id[cid] for cid, _ in fused[:TOP_K]]

		answer = answer_question(question, hits, client)

		print('=' * 70)
		print('Q:', question)
		print('   retrieved pages:', [c.page for c in hits])
		print('   found:          ', answer.found)
		print('   cited pages:    ', answer.cited_pages)
		print()
		print(answer.text)
		print()


if __name__ == '__main__':
	main()
