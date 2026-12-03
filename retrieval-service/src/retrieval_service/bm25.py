"""Build and query an in-memory BM25 index over document chunks."""

import math
import re
from collections import Counter
from dataclasses import dataclass

from retrieval_service.chunking import Chunk


@dataclass(frozen=True)
class BM25Index:
	"""Token statistics and chunks used to score lexical queries."""

	chunks: list[Chunk]
	term_freqs: list[Counter[str]]
	doc_freqs: dict[str, int]
	lengths: list[int]
	avg_length: float


def tokenize(text: str) -> list[str]:
	"""Extract lowercase alphanumeric tokens from text.

	Example:
	    >>> tokenize('Revenue grew 10%')
	    ['revenue', 'grew', '10']
	"""
	return re.findall(r'[a-z0-9]+', text.lower())


def build_index(chunks: list[Chunk]) -> BM25Index:
	"""Collect term and document frequencies for the supplied chunks.

	Example:
	    >>> index = build_index(
	    ...     [Chunk('report', 1, 0, 'revenue grew')]
	    ... )
	    >>> index.doc_freqs['revenue']
	    1
	"""
	term_freqs = []
	doc_freq = Counter()
	lengths = []

	for chunk in chunks:
		tokens = tokenize(chunk.text)
		here = Counter(tokens)
		doc_freq.update(here.keys())
		term_freqs.append(here)
		lengths.append(len(tokens))

	avg_length = sum(lengths) / len(chunks) if chunks else 0

	return BM25Index(chunks, term_freqs, doc_freq, lengths, avg_length)


def search(
	index: BM25Index, query: str, top_k: int = 5, k1: float = 1.5, b: float = 0.75
) -> list[tuple[Chunk, float]]:
	"""Return up to top_k matching chunks, ordered by BM25 score.

	Example:
	    >>> index = build_index(
	    ...     [Chunk('report', 1, 0, 'revenue grew')]
	    ... )
	    >>> results = search(index, 'revenue', top_k=1)
	    >>> results[0][0].page
	    1
	"""
	query_terms = tokenize(query)
	N = len(index.chunks)

	idfs = {
		term: math.log((N - index.doc_freqs[term] + 0.5) / (index.doc_freqs[term] + 0.5) + 1)
		for term in query_terms
	}

	scored = []
	for i in range(len(index.chunks)):
		length_factor = 1 - b + b * index.lengths[i] / index.avg_length
		total = 0.0
		for term in query_terms:
			f = index.term_freqs[i][term]
			if f == 0:
				continue

			total += idfs[term] * f * (k1 + 1) / (f + k1 * length_factor)

		if total > 0:
			scored.append((index.chunks[i], total))

	scored.sort(key=lambda x: x[1], reverse=True)
	return scored[:top_k]
