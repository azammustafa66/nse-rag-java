"""Shared document preparation for the exploratory scripts."""

from pathlib import Path

from retrieval_service.chunking import Chunk, chunk_page
from retrieval_service.cleaning import clean_page, find_boilerplate
from retrieval_service.extraction import extract_pages

DOC_ID = '4fc4a071157f446bfc96f71763159122059c9881870e245cb9383069906bf3e8'
ROOT = Path(__file__).resolve().parents[1]
PDF = ROOT.parent / 'fetch-service' / 'data' / 'raw' / f'{DOC_ID}.pdf'


def load_chunks(path: Path = PDF, doc_id: str = DOC_ID) -> list[Chunk]:
	"""Extract, clean, and chunk the pages of a PDF."""
	pages = extract_pages(str(path))
	boilerplate = find_boilerplate(pages)
	return [chunk for page in pages for chunk in chunk_page(doc_id, clean_page(page, boilerplate))]
