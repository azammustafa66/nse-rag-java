"""Checks for the catalogue ingestion worker without external API calls."""

import hashlib
from unittest.mock import MagicMock

import pytest

from retrieval_service import ingestion
from retrieval_service.extraction import Page


def test_rejects_pdf_with_wrong_hash():
	with pytest.raises(ValueError, match='hash'):
		ingestion.index_pdf('incorrect', b'pdf', MagicMock(), MagicMock())


def test_index_pdf_extracts_embeds_and_persists(monkeypatch):
	content = b'%PDF-example'
	doc_id = hashlib.sha256(content).hexdigest()
	monkeypatch.setattr(ingestion, 'extract_pages', lambda path: [Page(1, 'company revenue')])
	monkeypatch.setattr(ingestion, 'find_boilerplate', lambda pages: set())
	monkeypatch.setattr(ingestion, 'clean_page', lambda page, boilerplate: page)
	monkeypatch.setattr(ingestion, 'embed', lambda client, texts, task: [[1.0] * 1536] * len(texts))
	upsert = MagicMock()
	monkeypatch.setattr(ingestion.store, 'upsert_chunks', upsert)
	pool = MagicMock()
	assert ingestion.index_pdf(doc_id, content, MagicMock(), pool) == 1
	chunks = upsert.call_args.args[1]
	assert chunks[0].doc_id == doc_id
	assert chunks[0].page == 1


@pytest.mark.parametrize(('error', 'expected'), [(None, 'INGESTED'), (ValueError('bad'), 'FAILED')])
def test_process_one_updates_status(monkeypatch, error, expected):
	conn = MagicMock()
	conn.__enter__.return_value = conn
	conn.execute.return_value.fetchone.return_value = ('hash', b'pdf', None)
	monkeypatch.setattr(ingestion.psycopg, 'connect', lambda dsn: conn)
	index = MagicMock(side_effect=error, return_value=1)
	monkeypatch.setattr(ingestion, 'index_pdf', index)
	assert ingestion.process_one(MagicMock(), MagicMock(), 'unused')
	assert expected in conn.execute.call_args.args[0]
	assert conn.execute.call_args.args[1][-1] == 'hash'


def test_answer_merges_documents_and_identifies_cited_sources(monkeypatch):
	from retrieval_service import server
	from retrieval_service.answer import Answer
	from retrieval_service.chunking import Chunk
	from retrieval_service.pb import retrieval_pb2

	servicer = server.RetrievalServicer(MagicMock(), MagicMock())
	servicer._retrieve = lambda doc_id, question, top_k, context, query: [
		(Chunk(doc_id=doc_id, page=1, index=0, text='Revenue'), 0.5)
	]
	monkeypatch.setattr(server, 'answer_question', lambda question, hits, client: Answer('Revenue [2]', [1], True))
	monkeypatch.setattr(server, 'embed', lambda client, texts, task: [[0.1]])
	request = retrieval_pb2.AnswerRequest(doc_ids=['doc-a', 'doc-b'], question='Revenue?', top_k=5)
	response = servicer.Answer(request, MagicMock())
	assert [(s.doc_id, s.page) for s in response.retrieved_sources] == [('doc-a', 1), ('doc-b', 1)]
	assert [(s.doc_id, s.page) for s in response.cited_sources] == [('doc-b', 1)]


def test_sec_html_extracts_visible_text_and_indexes(monkeypatch):
	content = b'<html><head><title>hidden</title></head><body><ix:header>metadata</ix:header><p>Annual revenue</p><table><tr><td>2025</td><td>$42</td></tr></table><script>bad()</script></body></html>'
	doc_id = hashlib.sha256(content).hexdigest()
	monkeypatch.setattr(ingestion, 'embed', lambda client, texts, task: [[1.0] * 1536] * len(texts))
	upsert = MagicMock()
	monkeypatch.setattr(ingestion.store, 'upsert_chunks', upsert)
	assert ingestion.index_sec(doc_id, content, 'text/html', MagicMock(), MagicMock()) == 1
	chunk = upsert.call_args.args[1][0]
	assert chunk.page == 0
	assert 'Annual revenue' in chunk.text and '2025' in chunk.text and '$42' in chunk.text
	assert 'metadata' not in chunk.text and 'bad()' not in chunk.text


def test_worker_dispatches_sec_filings(monkeypatch):
	conn = MagicMock()
	conn.__enter__.return_value = conn
	conn.execute.return_value.fetchone.return_value = ('hash', b'filing', 'text/html')
	monkeypatch.setattr(ingestion.psycopg, 'connect', lambda dsn: conn)
	index = MagicMock(return_value=1)
	monkeypatch.setattr(ingestion, 'index_sec', index)
	assert ingestion.process_one(MagicMock(), MagicMock(), 'unused')
	assert index.call_args.args[:3] == ('hash', b'filing', 'text/html')
	assert 'INGESTED' in conn.execute.call_args.args[0]


def test_answer_keeps_at_least_one_source_per_document(monkeypatch):
	from retrieval_service import server
	from retrieval_service.answer import Answer
	from retrieval_service.chunking import Chunk
	from retrieval_service.pb import retrieval_pb2

	servicer = server.RetrievalServicer(MagicMock(), MagicMock())
	servicer._retrieve = lambda doc, question, top_k, context, query: [
		(Chunk(doc, 0, 0, f'{doc} revenue'), 0.1 if doc == 'older' else 0.9),
		(Chunk(doc, 0, 1, 'extra'), 0.8),
	]
	monkeypatch.setattr(server, 'embed', lambda *args: [[0.1]])
	monkeypatch.setattr(server, 'answer_question', lambda *args: Answer('ok', [], True))
	response = servicer.Answer(retrieval_pb2.AnswerRequest(doc_ids=['recent', 'older'], question='Revenue?', top_k=2), MagicMock())
	assert [source.doc_id for source in response.retrieved_sources] == ['recent', 'older']


def test_citations_identify_distinct_chunks_on_same_page(monkeypatch):
	from retrieval_service import server
	from retrieval_service.answer import Answer
	from retrieval_service.chunking import Chunk
	from retrieval_service.pb import retrieval_pb2

	servicer = server.RetrievalServicer(MagicMock(), MagicMock())
	servicer._retrieve = lambda *args: [(Chunk('doc', 0, 0, 'first passage'), 1.0),
		(Chunk('doc', 0, 1, 'second passage'), 0.9)]
	monkeypatch.setattr(server, 'embed', lambda *args: [[0.1]])
	monkeypatch.setattr(server, 'answer_question', lambda *args: Answer('First [1], second [2], again [1]', [0], True))
	response = servicer.Answer(retrieval_pb2.AnswerRequest(doc_id='doc', question='Revenue?', top_k=2), MagicMock())
	assert [(s.citation_number, s.chunk_id, s.excerpt) for s in response.cited_sources] == [
		(1, 'doc:0:0', 'first passage'), (2, 'doc:0:1', 'second passage')]


def test_embedding_retries_only_rate_limited_batch(monkeypatch):
	from types import SimpleNamespace

	from google.genai.errors import ClientError

	from retrieval_service import embedding

	details = {'error': {'details': [{'@type': 'type.googleapis.com/google.rpc.RetryInfo', 'retryDelay': '2s'}]}}
	client = MagicMock()
	client.models.embed_content.side_effect = [ClientError(429, details), SimpleNamespace(embeddings=[SimpleNamespace(values=[1.0, 0.0])])]
	sleep = MagicMock()
	monkeypatch.setattr(embedding.time, 'sleep', sleep)
	vectors = embedding.embed(client, ['test'], embedding.DOCUMENT)
	assert vectors.shape == (1, 2)
	sleep.assert_called_once_with(3.0)
	assert client.models.embed_content.call_count == 2


def test_embedding_retries_transient_server_error(monkeypatch):
	from types import SimpleNamespace

	from google.genai.errors import ServerError

	from retrieval_service import embedding

	client = MagicMock()
	client.models.embed_content.side_effect = [ServerError(503, {}), SimpleNamespace(embeddings=[SimpleNamespace(values=[1.0, 0.0])])]
	sleep = MagicMock()
	monkeypatch.setattr(embedding.time, 'sleep', sleep)
	assert embedding.embed(client, ['test'], embedding.DOCUMENT).shape == (1, 2)
	sleep.assert_called_once_with(2.0)


def test_embedding_does_not_retry_permanent_errors(monkeypatch):
	from google.genai.errors import ClientError

	from retrieval_service import embedding

	client = MagicMock()
	client.models.embed_content.side_effect = ClientError(400, {})
	sleep = MagicMock()
	monkeypatch.setattr(embedding.time, 'sleep', sleep)
	with pytest.raises(ClientError):
		embedding.embed(client, ['test'], embedding.DOCUMENT)
	sleep.assert_not_called()


def test_revenue_breakdown_query_targets_financial_table():
	from retrieval_service.bm25 import build_index, search
	from retrieval_service.chunking import Chunk
	from retrieval_service.server import _financial_breakdown_query

	chunks = [
		Chunk('doc', 0, 0, 'Businesses and revenue are affected by our strategy.'),
		Chunk('doc', 0, 1, 'Revenues by type. Segment revenues and total revenues: Services 100, Cloud 20.'),
	]
	question = 'Which businesses contributed most to revenue and what was their percentage distribution?'
	focused = _financial_breakdown_query(question)
	assert focused is not None
	assert search(build_index(chunks), focused, 1)[0][0].index == 1
	assert _financial_breakdown_query('How many employees are there?') is None


def test_multi_report_selection_gives_two_passages_per_filing(monkeypatch):
	from retrieval_service import server
	from retrieval_service.answer import Answer
	from retrieval_service.chunking import Chunk
	from retrieval_service.pb import retrieval_pb2

	servicer = server.RetrievalServicer(MagicMock(), MagicMock())
	servicer._retrieve = lambda doc, *args: [
		(Chunk(doc, 0, index, f'{doc} {index}'), 1.0 - index * 0.1)
		for index in range(3)
	]
	monkeypatch.setattr(server, 'embed', lambda *args: [[0.1]])
	monkeypatch.setattr(server, 'answer_question', lambda *args: Answer('ok', [], True))
	response = servicer.Answer(retrieval_pb2.AnswerRequest(doc_ids=['a', 'b'], question='Revenue?', top_k=4), MagicMock())
	assert [source.chunk_id for source in response.retrieved_sources] == ['a:0:0', 'a:0:1', 'b:0:0', 'b:0:1']
