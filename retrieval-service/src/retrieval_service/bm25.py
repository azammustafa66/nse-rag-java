import math
import re
from collections import Counter
from dataclasses import dataclass

from retrieval_service.chunking import Chunk


@dataclass(frozen=True)
class BM25Index:
	chunks: list[Chunk]
	term_freqs: list[Counter[str]]
	doc_freqs: dict[str, int]
	lengths: list[int]
	avg_length: float


def tokenize(text: str) -> list[str]:
	return re.findall(r'[a-z0-9]+', text.lower())


def build_index(chunks: list[Chunk]) -> BM25Index:
	term_freqs = []
	doc_freq = Counter()
	lengths = []

	for chunk in chunks:
		tokens = tokenize(chunk.text)
		here = Counter(tokens)
		print(here.keys())
		doc_freq.update(here.keys())
		term_freqs.append(here)
		lengths.append(len(tokens))

	avg_length = sum(lengths) / len(chunks) if chunks else 0

	return BM25Index(chunks, term_freqs, doc_freq, lengths, avg_length)


def search(
	index: BM25Index, query: str, top_k: int = 5, k1: float = 1.5, b: float = 0.75
) -> list[tuple[Chunk, float]]:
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


if __name__ == '__main__':
	tokens = tokenize(
		'As he crossed toward the pharmacy at the corner he involuntarily turned his head because of a burst of light that had ricocheted from his temple, and saw, with that quick smile with which we greet a rainbow or a rose, a blindingly white parallelogram of sky being unloaded from the van—a dresser with mirrors across which, as across a cinema screen, passed a flawlessly clear reflection of boughs sliding and swaying not arboreally, but with a human vacillation, produced by the nature of those who were carrying this sky, these boughs, this gliding façade.'
	)
	print(Counter(tokens).items())
