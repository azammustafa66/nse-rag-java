"""Compare sample text embeddings using cosine similarity."""

import math
import os

from dotenv import load_dotenv
from google import genai

TEXTS = [
	'Revenue grew 9.6% to \u20b91,78,650 crore in fiscal 2026.',  # 0
	'Total income from operations for the year was 1.78 lakh crore rupees.',  # 1 same meaning, different words
	'Infosys has been carbon neutral for seven years in a row.',  # 2
	'The Cybersecurity Risk Sub-committee is chaired by Michael Gibbs.',  # 3
]
QUERY = "what was the company's total revenue"


def embed(texts: list[str]) -> list[list[float]]:
	"""Request embeddings for the supplied texts."""
	result = client.models.embed_content(
		model='gemini-embedding-001',
		contents=texts,  # pyright: ignore[reportArgumentType]
		config={'output_dimensionality': 1536},
	)
	return [e.values for e in result.embeddings]  # type: ignore


def cosine(a: list[float], b: list[float]) -> float:
	"""Calculate cosine similarity between two vectors."""
	dot = sum(x * y for x, y in zip(a, b))
	norm_a = math.sqrt(sum(x**2 for x in a))
	norm_b = math.sqrt(sum(x**2 for x in b))

	return dot / (norm_a * norm_b)


if __name__ == '__main__':
	load_dotenv()
	client = genai.Client(api_key=os.environ['GEMINI_API_KEY'])
	vectors = embed(TEXTS + [QUERY])
	*docs, q = vectors

	print('dims:', len(q), ' norm of query vector:', round(cosine(q, q), 6))
	print('\nsimilarity of each text to the query:')
	for i, v in enumerate(docs):
		print(f'  text {i}: {cosine(q, v):+.4f}   {TEXTS[i][:60]}')

	print('\ntext 0 vs text 1 (same meaning, almost no shared words):')
	print(f'  {cosine(docs[0], docs[1]):+.4f}')
	print('text 0 vs text 2 (unrelated):')
	print(f'  {cosine(docs[0], docs[2]):+.4f}')
