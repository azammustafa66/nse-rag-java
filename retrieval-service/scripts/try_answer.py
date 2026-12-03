"""End to end: question -> hybrid retrieval -> grounded answer with page citations.

Reads chunks and vectors from Postgres. Run scripts/ingest.py first.

Run from the retrieval-service directory:
	uv run python scripts/try_answer.py
"""

import os

from common import DOC_ID
from dotenv import load_dotenv
from google import genai

from retrieval_service import store
from retrieval_service.answer import answer_question
from retrieval_service.bm25 import build_index, search
from retrieval_service.embedding import QUERY, embed
from retrieval_service.fusion import rrf

TOP_K = 5  # chunks sent to the LLM
CANDIDATES = 10  # chunks each retriever contributes to the fusion

QUESTIONS = [
	'What were consolidated revenues for fiscal 2026?',
	'Who chairs the Cybersecurity Risk Sub-committee?',
	"What is the company's Antarctic research budget?",  # must refuse
	'What was the employee attrition rate?',
]


def main() -> None:
	"""Run the sample questions through hybrid retrieval and answer generation."""
	load_dotenv()
	client = genai.Client(api_key=os.environ['GEMINI_API_KEY'])
	with store.connect() as conn:
		chunks = store.load_chunks(conn, DOC_ID)
		if not chunks:
			print(f'nothing stored for {DOC_ID}; run scripts/ingest.py first')
			return

		index = build_index(chunks)
		by_id = {c.chunk_id: c for c in chunks}

		for question in QUESTIONS:
			query = embed(client, [question], QUERY)[0]

			lexical = [c.chunk_id for c, _ in search(index, question, top_k=CANDIDATES)]
			semantic = [
				h.chunk.chunk_id for h in store.search_vectors(conn, DOC_ID, query, CANDIDATES)
			]

			fused = rrf([lexical, semantic])
			hits = [by_id[cid] for cid, _ in fused[:TOP_K]]

			answer = answer_question(question, hits, client)

			print('=' * 70)
			print('Q:', question)
			print('   retrieved pages:', [c.page for c in hits])
			print('   found:          ', answer.found)
			print('   cited pages:    ', answer.cited_pages)
			print()
			print(answer.text)
			print()


if __name__ == '__main__':
	main()
