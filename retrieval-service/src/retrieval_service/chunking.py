"""Split extracted pages into overlapping, identifiable chunks."""

from dataclasses import dataclass

from .extraction import Page


@dataclass(frozen=True)
class Chunk:
	"""Class for storing information about chunks"""

	doc_id: str
	page: int
	index: int
	text: str

	@property
	def chunk_id(self) -> str:
		"""Return the document, page, and chunk index as a stable identifier.

		Example:
		    >>> Chunk('report', 12, 0, 'Revenue').chunk_id
		    'report:12:0'
		"""
		return f'{self.doc_id}:{self.page}:{self.index}'


def chunk_page(doc_id: str, page: Page, size: int = 2500, overlap: int = 200) -> list[Chunk]:
	"""Split a page into overlapping chunks at sentence or word boundaries.

	Example:
	    >>> chunks = chunk_page(
	    ...     'report', Page(12, 'Revenue grew.')
	    ... )
	    >>> chunks[0].chunk_id, chunks[0].text
	    ('report:12:0', 'Revenue grew.')
	"""
	text = page.text
	chunks = []
	start = 0
	while start < len(text):
		end = min(start + size, len(text))

		if end < len(text):
			window_start = start + overlap + 1
			cut = text.rfind('. ', window_start, end)
			if cut != -1:
				end = cut + 1
			else:
				cut = text.rfind(' ', window_start, end)
				if cut != -1:
					end = cut + 1

		piece = text[start:end].strip()
		if piece:
			chunks.append(Chunk(doc_id=doc_id, page=page.number, index=len(chunks), text=piece))

		if end == len(text):
			break

		next_start = end - overlap
		space = text.rfind(' ', start + 1, next_start)
		if space != -1:
			next_start = space + 1

		start = next_start if next_start > start else end

	return chunks
