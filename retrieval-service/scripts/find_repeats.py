"""Inspect repeated lines before and after boilerplate cleaning."""

from collections import Counter

from common import PDF

from retrieval_service.cleaning import clean_page, find_boilerplate, normalize
from retrieval_service.extraction import Page, extract_pages


def top_lines(pages: list[Page], n: int = 20) -> list[tuple[str, int]]:
	"""Return the most common normalized lines across pages."""
	count = Counter()
	for page in pages:
		count.update({normalize(line) for line in page.text.splitlines() if line.strip()})

	return count.most_common(n)


if __name__ == '__main__':
	pages = extract_pages(str(PDF))
	boilerplate = find_boilerplate(pages)
	print('boilerplate lines:')
	for line in sorted(boilerplate):
		print('  ', line)

	cleaned = [clean_page(p, boilerplate) for p in pages]
	print('\nTop lines AFTER cleaning:')
	for line, n in top_lines(cleaned):
		print(f'{n:4d}  {line}')

	before = sum(len(p.text) for p in pages)
	after = sum(len(p.text) for p in cleaned)
	print(
		f'\nchars before: {before:,}  after: {after:,}  removed: {(before - after) / before if before else 0:.1%}'
	)
