"""Gemini embeddings for chunks and queries."""

import logging
import time

import numpy as np
from google import genai
from google.genai import errors, types

EMBED_MODEL = 'gemini-embedding-001'
DIMS = 1536
BATCH = 100

DOCUMENT = 'RETRIEVAL_DOCUMENT'
QUERY = 'RETRIEVAL_QUERY'
log = logging.getLogger(__name__)
MAX_QUOTA_RETRIES = 4


def embed(client: genai.Client, texts: list[str], task: str) -> np.ndarray:
	"""Embed texts in batches. One row per text, L2-normalised.

	Pass DOCUMENT when embedding stored chunks and QUERY when embedding
	a question. Document and query embeddings use different task types.

	Example:
	    client = genai.Client(api_key="your-api-key")
	    vectors = embed(client, ["What was revenue?"], QUERY)
	    print(vectors.shape)  # (1, 1536)

	This makes a Gemini API call.
	"""
	rows: list[list[float]] = []
	for start in range(0, len(texts), BATCH):
		for attempt in range(MAX_QUOTA_RETRIES + 1):
			try:
				response = client.models.embed_content(
					model=EMBED_MODEL,
					contents=texts[start : start + BATCH],  # pyright: ignore[reportArgumentType]
					config=types.EmbedContentConfig(task_type=task, output_dimensionality=DIMS),
				)
				break
			except errors.APIError as exc:
				if exc.code not in (429, 500, 502, 503, 504) or attempt == MAX_QUOTA_RETRIES:
					raise
				delay = _retry_delay(exc.details) if exc.code == 429 else min(30.0, 2.0 ** (attempt + 1))
				log.warning('Embedding service returned %s; retrying batch in %.1f seconds', exc.code, delay)
				time.sleep(delay)

		rows.extend(e.values for e in response.embeddings)  # type: ignore

	vectors = np.array(rows, dtype=np.float32)
	return vectors / np.linalg.norm(vectors, axis=1, keepdims=True)


def _retry_delay(details) -> float:
	"""Respect Google's RetryInfo; use a one-minute fallback if absent or malformed."""
	try:
		for item in details['error']['details']:
			if item.get('@type', '').endswith('google.rpc.RetryInfo'):
				value = item['retryDelay']
				if value.endswith('s'):
					return min(300.0, max(1.0, float(value[:-1]) + 1.0))
	except (KeyError, TypeError, ValueError, AttributeError):
		pass
	return 60.0
