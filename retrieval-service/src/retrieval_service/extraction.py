"""Extract text and page numbers from PDF documents."""

from dataclasses import dataclass

import pdfplumber


@dataclass(frozen=True)
class Page:
	"""Text extracted from a single, one-based PDF page."""

	number: int
	text: str


def extract_pages(path: str) -> list[Page]:
	"""Extract deduplicated text from each page of a PDF.

	Example:
	    pages = extract_pages("report.pdf")
	    print(pages[0].number, pages[0].text)
	"""
	pages: list[Page] = []
	with pdfplumber.open(path) as file:
		for page in file.pages:
			pages.append(
				Page(number=page.page_number, text=page.dedupe_chars().extract_text() or '')
			)

	return pages
