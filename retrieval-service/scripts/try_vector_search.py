"""Explore vector search over an annual report."""

import math
import os

from common import load_chunks
from dotenv import load_dotenv
from google import genai


def embed(texts: list[str]) -> list[list[float]]:
	"""Embed a list of texts, 50 at a time."""
	out = []
	for i in range(0, len(texts), 50):
		batch = texts[i : i + 50]
		result = client.models.embed_content(
			model='gemini-embedding-001',
			contents=batch,
			config={'output_dimensionality': 1536},
		)
		out.extend(e.values for e in result.embeddings)
		print(f'  embedded {len(out)}/{len(texts)}')
	return out


def cosine(a: list[float], b: list[float]) -> float:
	"""Calculate cosine similarity between two vectors."""
	dot = sum(x * y for x, y in zip(a, b))
	norm_a = math.sqrt(sum(x**2 for x in a))
	norm_b = math.sqrt(sum(x**2 for x in b))

	return dot / (norm_a * norm_b)


if __name__ == '__main__':
	load_dotenv()
	client = genai.Client(api_key=os.environ['GEMINI_API_KEY'])
	chunks = load_chunks()
	for c in chunks:
		t = c.text.lower()
		if 'turnover' in t or 'attrition' in t:
			print(f'p{c.page:<4d} {" ".join(c.text.split())[:150]}')
	print(f'{len(chunks)} chunks, embedding now (takes a minute)...')

	vectors = embed([c.text for c in chunks])

	for query in ['employee attrition rate', 'total revenue fiscal 2026']:
		qv = embed([query])[0]
		scored = [(cosine(qv, v), c) for v, c in zip(vectors, chunks)]
		scored.sort(reverse=True, key=lambda x: x[0])

		print(f'\n=== {query} ===')
		for score, chunk in scored[:3]:
			snippet = ' '.join(chunk.text.split())[:110]
			print(f'  {score:.4f}  p{chunk.page:<4d} {snippet}')
