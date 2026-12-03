import re
from collections import Counter

from .extraction import Page


def normalize(line: str) -> str:
	# Digits → "#", so "Report 2025-26 47" and "Report 2025-26 48" become the same line.
	return re.sub(r'\d+', '#', line.strip())


def find_boilerplate(pages: list[Page], min_fraction: float = 0.20) -> set[str]:
	counts = Counter()
	for page in pages:
		lines_on_this_page = set()
		for line in page.text.splitlines():
			line = line.strip()
			if line:  # same as "if not line: continue"
				lines_on_this_page.add(normalize(line))
		counts.update(lines_on_this_page)

	total_pages = len(pages)
	return {line for line, n in counts.items() if n / total_pages >= min_fraction}


def clean_page(page: Page, boilerplate: set[str], edge: int = 6) -> Page:
	lines = [line.strip() for line in page.text.splitlines() if line.strip()]
	kept = []
	for i, line in enumerate(lines):
		near_edge = i < edge or i >= len(lines) - edge
		in_boilerplate = normalize(line) in boilerplate

		if near_edge and in_boilerplate:
			continue
		kept.append(line)

	text = '\n'.join(kept)
	text = text.replace('`', '₹')
	return Page(page.number, text)
