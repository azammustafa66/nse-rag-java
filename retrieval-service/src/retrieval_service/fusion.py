"""Combine ranked retrieval results using reciprocal rank fusion."""


def rrf(rankings: list[list[str]], k: int = 60) -> list[tuple[str, float]]:
	"""Fuse several ranked lists of chunk IDs into one.

	rankings: one list per method, each ordered best-first.
	Returns (chunk_id, score) pairs, best-first.

	Example:
	    >>> results = rrf([['a', 'b'], ['b', 'a']])
	    >>> sorted(chunk_id for chunk_id, _ in results)
	    ['a', 'b']
	"""
	scores: dict[str, float] = {}

	for ranking in rankings:
		for position, chunk_id in enumerate(ranking):
			rank = position + 1
			points = 1 / (k + rank)
			scores[chunk_id] = scores.get(chunk_id, 0.0) + points

	return sorted(scores.items(), key=lambda x: x[1], reverse=True)
