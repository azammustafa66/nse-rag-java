from pathlib import Path

from rank_bm25 import BM25Okapi

from retrieval_service.bm25 import build_index, search
from retrieval_service.chunking import chunk_page
from retrieval_service.cleaning import clean_page, find_boilerplate
from retrieval_service.extraction import extract_pages

REPO = Path(__file__).resolve().parents[2]
DOC_ID = '4fc4a071157f446bfc96f71763159122059c9881870e245cb9383069906bf3e8'
PATH = REPO / 'fetch-service' / 'data' / 'raw' / f'{DOC_ID}.pdf'

pages = extract_pages(str(PATH))
boilerplate = find_boilerplate(pages)
cleaned = [clean_page(p, boilerplate) for p in pages]
chunks = [c for p in cleaned for c in chunk_page(DOC_ID, p)]
index = build_index(chunks)

print(f'{len(chunks)} chunks, avg {index.avg_length:.0f} tokens\n')

QUERIES = [
	'attrition rate',
	'carbon neutral',
	'total revenue fiscal 2026',
	'dividend per share',
	'cybersecurity risk',
]

for q in QUERIES:
	print(f'=== {q} ===')
	for chunk, score in search(index, q, top_k=3):
		snippet = ' '.join(chunk.text.split())[:110]
		print(f'  {score:6.2f}  p{chunk.page:<4d} {snippet}')
	print()
