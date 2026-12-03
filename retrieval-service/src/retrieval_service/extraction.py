from dataclasses import dataclass

import pdfplumber


@dataclass(frozen=True)
class Page:
	number: int
	text: str


def extract_pages(path: str) -> list[Page]:
	"""
	Extracts pages from a PDF file and returns a list of Page objects.
	"""
	pages: list[Page] = []
	with pdfplumber.open(path) as file:
		for page in file.pages:
			pages.append(
				Page(number=page.page_number, text=page.dedupe_chars().extract_text() or '')
			)

	return pages


if __name__ == '__main__':
	# TEMPORARY: a quick look at the output. Move it into a test or script later.
	pages = extract_pages(
		'../fetch-service/data/raw/4fc4a071157f446bfc96f71763159122059c9881870e245cb9383069906bf3e8.pdf'
	)
	print('pages:', len(pages))
	for p in pages[:10]:
		print(p.number, len(p.text))  # characters on each of the first 10 pages
	print('----- page 5 -----')
	print(pages[4].text[:800])
