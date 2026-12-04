"""Turn retrieved chunks into a grounded, cited answer."""

import re
from dataclasses import dataclass

from google import genai
from google.genai import types

from retrieval_service.chunking import Chunk

MODEL = 'gemini-3.8-flash'
NOT_FOUND = 'NOT_FOUND_IN_EXCERPTS'

SYSTEM = f"""You answer questions about a company's annual report.

You will be given numbered excerpts from that report. Follow these rules:

1. Answer using only the excerpts you are given.
2. Do not use anything you know about this company from any other source.
   If you find yourself recalling a figure rather than reading it in an
   excerpt, stop.
3. After every factual claim, cite the excerpt it came from in square
   brackets, like [2]. Use several if the claim needs them, like [1][3].
4. If the excerpts only support part of the answer, provide that part with
   citations and clearly identify what is missing. If they support none of it,
   reply with exactly {NOT_FOUND} and nothing else. Never guess.
5. When asked for percentage distribution, calculate percentages from cited
   revenue figures and totals when available; label them as calculated and do
   not add overlapping subtotals to their component categories.

Be brief. Quote figures exactly as they appear, including currency and unit."""


@dataclass(frozen=True)
class Answer:
	"""Generated answer, cited page numbers, and whether an answer was found."""

	text: str
	cited_pages: list[int]
	found: bool


def build_context(hits: list[Chunk]) -> str:
	"""Format the retrieved chunks as numbered excerpts.

	Each chunk becomes a block like:

	    [1] 78
	    Our consolidated revenues in reported currency terms...

	Blocks separated by a blank line. Numbering starts at 1 — the model
	sees 1-based numbers, `hits` is 0-based. That gap matters in
	parse_citations.
	"""
	blocks = []
	for idx, chunk in enumerate(hits, 1):
		blocks.append(f'[{idx}] document {chunk.doc_id}, page {chunk.page}\n{chunk.text}')

	return '\n\n'.join(blocks)


def build_user_block(question: str, context: str) -> str:
	r"""Combine excerpts and a question into the text sent to the model.

	Example:
	    >>> build_user_block(
	    ...     'Revenue?', '[1] 78\nRevenue grew.'
	    ... )
	    'EXCERPTS:\n\n[1] 78\nRevenue grew.\n\n---\n\nQUESTION: Revenue?'
	"""
	return f'EXCERPTS:\n\n{context}\n\n---\n\nQUESTION: {question}'


def parse_citations(text: str, hits: list[Chunk]) -> list[int]:
	"""Map [n] markers in the answer back to page numbers.

	"Revenue grew 4% [1] on an export base [3]."  ->  [78, 79]

	Pages in the order first cited, duplicates removed. A marker outside
	the range of `hits` is skipped, not an error — the model occasionally
	invents one.
	"""
	markers = re.findall(r'\[(\d+)\]', text)
	markers = [int(page) for page in markers]
	pages = []

	for marker in markers:
		idx = marker - 1
		if not 0 <= idx < len(hits):
			continue
		page = hits[idx].page
		if page not in pages:
			pages.append(page)

	return pages


def answer_question(question: str, hits: list[Chunk], client: genai.Client) -> Answer:
	"""Ask Gemini to answer using the retrieved chunks as context.

	Example:
	    client = genai.Client(api_key="your-api-key")
	    result = answer_question("What was revenue?", hits, client)
	    print(result.text, result.cited_pages)

	This makes a Gemini API call; `hits` is a list of retrieved Chunk objects.
	"""
	context = build_context(hits)
	user_block = build_user_block(question, context)
	response = client.models.generate_content(
		model=MODEL,
		contents=user_block,
		config=types.GenerateContentConfig(
			system_instruction=SYSTEM,
			temperature=0.0,
		),
	)
	text = (response.text or '').strip()
	found = NOT_FOUND not in text
	cited = parse_citations(text, hits) if found else []
	return Answer(text=text, cited_pages=cited, found=found)
