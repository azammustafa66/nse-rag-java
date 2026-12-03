"""Gemini embeddings for chunks and queries."""

import numpy as np
from google import genai
from google.genai import types

EMBED_MODEL = 'gemini-embedding-001'
DIMS = 1536
BATCH = 100

DOCUMENT = 'RETRIEVAL_DOCUMENT'
QUERY = 'RETRIEVAL_QUERY'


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
		response = client.models.embed_content(
			model=EMBED_MODEL,
			contents=texts[start : start + BATCH],  # pyright: ignore[reportArgumentType]
			config=types.EmbedContentConfig(
				task_type=task,
				output_dimensionality=DIMS,
			),
		)
		rows.extend(e.values for e in response.embeddings)  # type: ignore

	vectors = np.array(rows, dtype=np.float32)
	return vectors / np.linalg.norm(vectors, axis=1, keepdims=True)
