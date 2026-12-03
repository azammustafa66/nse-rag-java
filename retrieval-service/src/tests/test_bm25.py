import math

from retrieval_service.bm25 import build_index, search
from retrieval_service.chunking import Chunk

TEXTS = [
	'attrition attrition attrition rate',  # D0: 3 mentions, 4 tokens
	'attrition rate',  # D1: 1 mention, 2 tokens
	'revenue margin growth',  # D2: no attrition
	'attrition revenue margin growth profit cost tax debt equity cash',  # D3: 1 mention, 10 tokens
]
CHUNKS = [Chunk(doc_id='test', page=i, index=0, text=t) for i, t in enumerate(TEXTS)]


def test_index_counts():
	index = build_index(CHUNKS)
	assert len(index.chunks) == 4
	assert index.lengths == [4, 2, 3, 10]
	assert index.avg_length == 4.75
	assert index.doc_freqs['attrition'] == 3  # in D0, D1, D3 — NOT 5 occurrences
	assert index.doc_freqs['profit'] == 1
	assert index.doc_freqs['nosuchword'] == 0  # Counter default, no KeyError
	assert max(index.doc_freqs.values()) <= len(index.chunks)


def test_single_term_ranking():
	index = build_index(CHUNKS)
	results = search(index, 'attrition', top_k=10)

	assert [c.page for c, _ in results] == [0, 1, 3]  # D2 excluded: f == 0
	assert math.isclose(results[0][1], 0.618888, abs_tol=1e-5)
	assert math.isclose(results[1][1], 0.482336, abs_tol=1e-5)
	assert math.isclose(results[2][1], 0.238201, abs_tol=1e-5)


def test_saturation_and_length():
	index = build_index(CHUNKS)
	s = {c.page: v for c, v in search(index, 'attrition', top_k=10)}

	# D0 has 3x the mentions of D1 but only ~1.28x the score -> TF saturates
	assert 1.2 < s[0] / s[1] < 1.4
	# D1 and D3 both have ONE mention; D3 is 5x longer -> ~2x lower score
	assert 1.9 < s[1] / s[3] < 2.2


def test_idf_dominates():
	index = build_index(CHUNKS)
	results = search(index, 'attrition profit', top_k=10)

	# D3 is the LONGEST chunk with only one mention of each term, yet it wins,
	# because `profit` (df=1) carries 3.38x the IDF of `attrition` (df=3).
	assert results[0][0].page == 3
	assert math.isclose(results[0][1], 1.042260, abs_tol=1e-5)
	assert [c.page for c, _ in results] == [3, 0, 1]


def test_top_k_is_exact():
	index = build_index(CHUNKS)
	assert len(search(index, 'attrition', top_k=2)) == 2  # catches the [:top_k + 1] bug
