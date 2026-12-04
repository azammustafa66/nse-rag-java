"""gRPC server exposing hybrid retrieval to the Java query service.

uv run python -m retrieval_service.server
"""

import os
import re
import threading
from concurrent import futures

import grpc
from dotenv import load_dotenv
from google import genai
from grpc_health.v1 import health, health_pb2, health_pb2_grpc
from grpc_reflection.v1alpha import reflection
from psycopg_pool import ConnectionPool

from retrieval_service import ingestion, store
from retrieval_service.answer import answer_question
from retrieval_service.bm25 import BM25Index, build_index, search
from retrieval_service.chunking import Chunk
from retrieval_service.embedding import QUERY, embed
from retrieval_service.fusion import rrf
from retrieval_service.pb import retrieval_pb2, retrieval_pb2_grpc

MAX_WORKERS = 8
DEFAULT_TOP_K = 5
CANDIDATES = 20  # chunks each retriever contributes to the fusion

SERVICE_NAME = retrieval_pb2.DESCRIPTOR.services_by_name['Retrieval'].full_name


def _financial_breakdown_query(question: str) -> str | None:
	"""Translate common revenue-breakdown wording into filing terminology."""
	q = question.lower()
	if re.search(r'\b(revenues?|sales)\b', q) and re.search(
		r'\b(business(?:es)?|segments?|distribution|breakdown|contribut\w*|percent(?:age)?|share|product(?:s)?)\b|%', q
	):
		return 'revenues by type total revenues segment revenues net sales by product and service'
	return None


class RetrievalServicer(retrieval_pb2_grpc.RetrievalServicer):
	"""Hybrid retrieval over chunks stored in Postgres.

	The class and method names come from the proto. grpc dispatches on
	the exact RPC name, which is why `Retrieve` keeps its capital R
	while nothing else here does.
	"""

	def __init__(self, client: genai.Client, pool: ConnectionPool) -> None:
		self.client = client
		self.pool = pool
		self.indexes: dict[str, tuple[list[Chunk], BM25Index]] = {}
		self.lock = threading.Lock()

	def invalidate_index(self, doc_id: str) -> None:
		"""Discard a cached BM25 index after a document is re-indexed."""
		with self.lock:
			self.indexes.pop(doc_id, None)

	def _index_for(self, doc_id: str) -> tuple[list[Chunk], BM25Index] | None:
		"""Chunks and BM25 index for a document, built once then cached.

		BM25 needs the whole corpus to compute IDF, so this reads every
		row for the document. Without the cache it would happen on every
		request. Returns None when the document has no chunks stored.
		"""
		with self.lock:
			cached = self.indexes.get(doc_id)
			if cached is not None:
				return cached

			with self.pool.connection() as conn:
				chunks = store.load_chunks(conn, doc_id)

			if not chunks:
				return None

			entry = (chunks, build_index(chunks))
			self.indexes[doc_id] = entry
			print(f'built BM25 index for {doc_id}: {len(chunks)} chunks')
			return entry

	def _retrieve(
		self, doc_id: str, question: str, top_k: int, context, query_vector=None
	) -> list[tuple[Chunk, float]]:
		"""Hybrid retrieval, shared by both RPCs.

		Returns (chunk, fused score) pairs in rank order. Aborts for an
		unknown doc_id so the caller can tell "no such document" from
		"nothing matched the question".
		"""

		if not doc_id or not question:
			context.abort(
				grpc.StatusCode.INVALID_ARGUMENT,
				'doc_id and question are both required',
			)

		entry = self._index_for(doc_id)
		if entry is None:
			context.abort(
				grpc.StatusCode.NOT_FOUND,
				f'no chunks stored for doc_id {doc_id}',
			)
			return []  # unreachable: abort raises
		chunks, index = entry

		query = query_vector if query_vector is not None else embed(self.client, [question], QUERY)[0]

		lexical = [c.chunk_id for c, _ in search(index, question, top_k=CANDIDATES)]

		with self.pool.connection() as conn:
			semantic = [
				hit.chunk.chunk_id for hit in store.search_vectors(conn, doc_id, query, CANDIDATES)
			]

		rankings = [lexical, semantic]
		focused_query = _financial_breakdown_query(question)
		focused = [c.chunk_id for c, _ in search(index, focused_query, top_k=CANDIDATES)] if focused_query else []
		if focused:
			rankings.append(focused)
		fused = rrf(rankings)
		by_id = {c.chunk_id: c for c in chunks}
		if focused:
			# Prefer a breakdown table with a total over generic revenue discussion.
			def is_revenue_table(chunk_id):
				text = ' '.join(by_id[chunk_id].text.lower().split())
				heading = re.search(r'(revenues?|sales).{0,40}by (type|segment|product|service|categor)', text)
				return bool(heading and re.search(r'total (net )?(revenues?|sales)', text) and re.search(r'\d[\d,]{2,}', text))

			best = next((chunk_id for chunk_id in focused if is_revenue_table(chunk_id)), focused[0])
			fused = [(best, dict(fused)[best])] + [(key, score) for key, score in fused if key != best]

		return [(by_id[chunk_id], score) for chunk_id, score in fused[:top_k]]

	def Retrieve(self, request, context):
		"""BM25 and vector search, fused with RRF. Returns top_k chunks."""
		pairs = self._retrieve(
			request.doc_id, request.question, request.top_k or DEFAULT_TOP_K, context
		)

		return retrieval_pb2.RetrieveResponse(
			chunks=[
				retrieval_pb2.RetrievedChunk(
					chunk_id=chunk.chunk_id,
					page=chunk.page,
					text=chunk.text,
					score=float(score),
				)
				for chunk, score in pairs
			]
		)

	def Answer(self, request, context):
		"""Retrieve, then generate an answer grounded in those chunks."""
		doc_ids = list(dict.fromkeys(request.doc_ids or ([request.doc_id] if request.doc_id else [])))
		if not doc_ids:
			context.abort(grpc.StatusCode.INVALID_ARGUMENT, 'at least one doc_id is required')
		if not request.question:
			context.abort(grpc.StatusCode.INVALID_ARGUMENT, 'question is required')
		query = embed(self.client, [request.question], QUERY)[0]
		limit = request.top_k or DEFAULT_TOP_K
		per_document = [self._retrieve(doc_id, request.question, limit, context, query) for doc_id in doc_ids]
		# Give each filing equal initial coverage, then use the highest-ranked extras.
		per_filing = max(1, min(2, limit // len(doc_ids)))
		selected = [pair for items in per_document for pair in items[:per_filing]][:limit]
		remaining = [pair for items in per_document for pair in items[per_filing:]]
		remaining.sort(key=lambda pair: pair[1], reverse=True)
		pairs = selected + remaining[:limit - len(selected)]
		hits = [chunk for chunk, _ in pairs]

		answer = answer_question(request.question, hits, self.client)
		cited_numbers = list(dict.fromkeys(
			int(marker) for marker in re.findall(r'\[(\d+)\]', answer.text)
			if 1 <= int(marker) <= len(hits)
		)) if answer.found else []

		def source(number):
			chunk = hits[number - 1]
			return retrieval_pb2.DocumentPage(
				doc_id=chunk.doc_id, page=chunk.page, chunk_id=chunk.chunk_id,
				excerpt=chunk.text, citation_number=number,
			)

		return retrieval_pb2.AnswerResponse(
			text=answer.text,
			cited_pages=answer.cited_pages,
			found=answer.found,
			retrieved_pages=[c.page for c in hits],
			cited_sources=[source(number) for number in cited_numbers],
			retrieved_sources=[source(number) for number in range(1, len(hits) + 1)],
		)


def serve() -> None:
	"""Start the server and block until it is terminated."""
	load_dotenv()
	port = int(os.environ.get('RETRIEVAL_PORT', '50051'))

	client = genai.Client(api_key=os.environ['GEMINI_API_KEY'])
	pool = store.make_pool(max_size=MAX_WORKERS)

	# Prepare storage before accepting new ingestion work.
	with store.connect() as connection:
		store.create_schema(connection)
	stop_worker = threading.Event()
	servicer = RetrievalServicer(client, pool)
	worker = threading.Thread(target=ingestion.run_worker, args=(stop_worker, client, pool),
		kwargs={"on_index": servicer.invalidate_index}, daemon=True)

	server = grpc.server(futures.ThreadPoolExecutor(max_workers=MAX_WORKERS), options=(('grpc.so_reuseport', 0),))
	retrieval_pb2_grpc.add_RetrievalServicer_to_server(servicer, server)

	health_servicer = health.HealthServicer()
	health_pb2_grpc.add_HealthServicer_to_server(health_servicer, server)
	health_servicer.set(SERVICE_NAME, health_pb2.HealthCheckResponse.SERVING)

	reflection.enable_server_reflection((SERVICE_NAME, reflection.SERVICE_NAME), server)

	server.add_insecure_port(f'[::]:{port}')
	server.start()
	worker.start()
	print(f'retrieval service listening on {port}')

	try:
		server.wait_for_termination()
	except KeyboardInterrupt:
		stop_worker.set()
		server.stop(grace=5)
		worker.join(timeout=5)
		pool.close()


if __name__ == '__main__':
	serve()
