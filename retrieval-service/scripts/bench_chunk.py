"""Inspect the size distribution of chunks from the sample report."""

from common import load_chunks


def main() -> None:
	"""Print chunk size statistics and one sample chunk."""
	chunks = load_chunks()
	sizes = [len(c.text) for c in chunks]
	print('chunks:', len(chunks))
	if not sizes:
		return
	print('smallest:', min(sizes), ' largest:', max(sizes), ' average:', sum(sizes) // len(sizes))
	print('tiny chunks (< 100 chars):', sum(1 for s in sizes if s < 100))
	print('--- sample ---')
	if chunks:
		sample = chunks[min(300, len(chunks) - 1)]
		print(sample.chunk_id)
		print(sample.text)


if __name__ == '__main__':
	main()
