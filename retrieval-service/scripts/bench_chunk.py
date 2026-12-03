from retrieval_service.chunking import chunk_page
from retrieval_service.cleaning import clean_page, find_boilerplate
from retrieval_service.extraction import extract_pages

PATH = (
	'../fetch-service/data/raw/4fc4a071157f446bfc96f71763159122059c9881870e245cb9383069906bf3e8.pdf'
)
DOC_ID = '4fc4a071157f446bfc96f71763159122059c9881870e245cb9383069906bf3e8'

pages = extract_pages(PATH)
boilerplate = find_boilerplate(pages)
cleaned = [clean_page(p, boilerplate) for p in pages]
chunks = [c for p in cleaned for c in chunk_page(DOC_ID, p)]

sizes = [len(c.text) for c in chunks]
print('chunks:', len(chunks))
print('smallest:', min(sizes), ' largest:', max(sizes), ' average:', sum(sizes) // len(sizes))
print('tiny chunks (< 100 chars):', sum(1 for s in sizes if s < 100))
print('--- sample ---')
print(chunks[300].chunk_id)
print(chunks[300].text)
