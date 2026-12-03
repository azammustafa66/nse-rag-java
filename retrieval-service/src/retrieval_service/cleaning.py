"""Remove recurring page-edge boilerplate from extracted text."""

import re
from collections import Counter

from .extraction import Page


def normalize(line: str) -> str:
	"""Strip surrounding whitespace and replace digit groups for comparison.

	Example:
	    >>> normalize(' Report 2025 - page 47 ')
	    'Report # - page #'
	"""
	# Digits → "#", so "Report 2025-26 47" and "Report 2025-26 48" become the same line.
	return re.sub(r'\d+', '#', line.strip())


def find_boilerplate(pages: list[Page], min_fraction: float = 0.20) -> set[str]:
	"""Identify normalized lines appearing on at least the given fraction of pages.

	Example:
	    >>> pages = [
	    ...     Page(1, 'Report 2025'),
	    ...     Page(2, 'Report 2026'),
	    ... ]
	    >>> find_boilerplate(pages, min_fraction=1.0)
	    {'Report #'}
	"""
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
	r"""Remove recurring edge lines and normalize the rupee symbol.

	Example:
	    >>> page = Page(1, 'Report 2025\nRevenue `100')
	    >>> clean_page(page, {'Report #'}).text
	    'Revenue ₹100'
	"""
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
