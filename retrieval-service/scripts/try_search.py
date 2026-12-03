"""Explore BM25 search over an annual report."""

from common import load_chunks

from retrieval_service.bm25 import build_index, search


def main() -> None:
	"""Print BM25 results for sample queries."""
	chunks = load_chunks()
	index = build_index(chunks)

	print(f'{len(chunks)} chunks, avg {index.avg_length:.0f} tokens\n')

	QUERIES = [
		'attrition rate',
		'carbon neutral',
		'total revenue fiscal 2026',
		'dividend per share',
		'cybersecurity risk',
	]

	for q in QUERIES:
		print(f'=== {q} ===')
		for chunk, score in search(index, q, top_k=3):
			snippet = ' '.join(chunk.text.split())[:110]
			print(f'  {score:6.2f}  p{chunk.page:<4d} {snippet}')
		print()


if __name__ == '__main__':
	main()
