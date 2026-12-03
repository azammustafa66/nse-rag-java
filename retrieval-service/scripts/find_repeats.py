import re
from collections import Counter

from retrieval_service.cleaning import clean_page, find_boilerplate, normalize
from retrieval_service.extraction import Page, extract_pages

PATH = (
	'../fetch-service/data/raw/4fc4a071157f446bfc96f71763159122059c9881870e245cb9383069906bf3e8.pdf'
)


def top_lines(pages: list[Page], n: int = 20) -> list[tuple[str, int]]:
	count = Counter()
	for page in pages:
		count.update({normalize(line) for line in page.text.splitlines() if line.strip()})

	return count.most_common(n)


if __name__ == '__main__':
	pages = extract_pages(PATH)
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
	print(f'\nchars before: {before:,}  after: {after:,}  removed: {(before - after) / before:.1%}')
