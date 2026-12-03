from collections import Counter

from retrieval_service.chunking import Chunk


def count_occurence_in_chunk(q: str, D: Chunk):
	text = D.text
	word_count = Counter(text.split())

	print(f'The word {q} appears {word_count.get(q, 0)} times')
