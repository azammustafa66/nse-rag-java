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
		# e.g. "4fc4a071...:112:1" means document, page 112, second chunk on that page
		return f'{self.doc_id}:{self.page}:{self.index}'


def chunk_page(doc_id: str, page: Page, size: int = 2500, overlap: int = 200) -> list[Chunk]:
	"""Split one page's text into overlapping chunks, cutting at sentence or word boundaries."""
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
