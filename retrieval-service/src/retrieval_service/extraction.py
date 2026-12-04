"""Extract text and page numbers from PDF documents."""

from dataclasses import dataclass
from html.parser import HTMLParser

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


def extract_sec_text(content: bytes, media_type: str) -> list[Page]:
	"""Extract SEC HTML or plain text. Page 0 means the source has no PDF pages."""
	try:
		text = content.decode('utf-8-sig')
	except UnicodeDecodeError:
		text = content.decode('cp1252', errors='replace')
	if media_type == 'text/plain':
		return [Page(0, text)]
	if media_type != 'text/html':
		raise ValueError(f'Unsupported SEC filing type: {media_type}')
	parser = _FilingHTMLParser()
	parser.feed(text)
	parser.close()
	return [Page(0, ''.join(parser.parts))]


class _FilingHTMLParser(HTMLParser):
	"""Collect visible filing text while preserving table and block boundaries."""

	_BLOCKS = frozenset(('p', 'div', 'br', 'tr', 'li', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'table'))
	_HIDDEN = frozenset(('script', 'style', 'head', 'ix:hidden', 'ix:header'))

	def __init__(self):
		super().__init__(convert_charrefs=True)
		self.parts: list[str] = []
		self.hidden_depth = 0
		self.hidden_tag = None

	def handle_starttag(self, tag, attrs):
		if self.hidden_depth:
			if tag == self.hidden_tag:
				self.hidden_depth += 1
			return
		if tag in self._HIDDEN:
			self.hidden_depth = 1
			self.hidden_tag = tag
		elif tag in self._BLOCKS:
			self.parts.append('\n')
		elif tag in ('td', 'th'):
			self.parts.append(' ')

	def handle_startendtag(self, tag, attrs):
		if not self.hidden_depth and tag in self._BLOCKS:
			self.parts.append('\n')

	def handle_endtag(self, tag):
		if self.hidden_depth:
			if tag == self.hidden_tag:
				self.hidden_depth -= 1
		elif tag in self._BLOCKS:
			self.parts.append('\n')
		elif tag in ('td', 'th'):
			self.parts.append(' ')

	def handle_data(self, data):
		if not self.hidden_depth:
			self.parts.append(data)
