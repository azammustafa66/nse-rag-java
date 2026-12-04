package nserag.apiservice.ask;

import java.util.List;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;

import lombok.RequiredArgsConstructor;
import nserag.apiservice.catalog.Document;
import nserag.apiservice.jobs.AnswerJobService;
import nserag.apiservice.catalog.DocumentRepository;
import nserag.retrieval.v1.AnswerResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class AnswerService {

	private static final int TOP_K = 5;

	private final RetrievalClient retrieval;
	private final DocumentRepository documents;
	private final AnswerJobService jobs;
	/**
	 * Answers a question against a stored document.
	 *
	 * <p>Retrieval and generation both happen in the Python service. This
	 * maps its protobuf reply onto the HTTP contract.
	 */
	public ResponseEntity<?> answer(AskRequest request) {
		List<String> docIds;
		if (request.jobId() != null && !request.jobId().isBlank()) {
			var job = jobs.get(request.jobId());
			if (!job.ready()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Reports are not ready");
			docIds = job.documentIds();
			if (docIds.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT, "No prepared documents");
			for (String id : docIds) {
				var doc = documents.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Prepared document not found"));
				if (doc.getStatus() != nserag.apiservice.catalog.DocumentStatus.INGESTED)
					throw new ResponseStatusException(HttpStatus.CONFLICT, "Prepared document is no longer ingested");
			}
		} else if (request.docId() != null && !request.docId().isBlank()) {
			docIds = List.of(request.docId());
		} else {
			String symbol = request.symbol().trim().toUpperCase(Locale.ROOT);
			List<Document> matches;
			if (request.fiscalYear() != null && !request.fiscalYear().isBlank()) {
				Document latest = documents.findBySymbolAndFiscalYear(symbol, request.fiscalYear().trim())
						.stream().max(Comparator.comparing(Document::getPublishedAt,
								Comparator.nullsFirst(Comparator.naturalOrder())))
						.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
				matches = List.of(latest);
			} else {
				matches = documents.findBySymbol(symbol);
				if (request.fromFiscalYear() != null) {
					matches = matches.stream().filter(d -> {
						try {
							int year = Integer.parseInt(d.getFiscalYear());
							return year >= request.fromFiscalYear() && year <= request.toFiscalYear();
						} catch (NumberFormatException ex) { return false; }
					}).toList();
				}
				if (matches.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found");
			}
			if (matches.stream().anyMatch(d -> d.getStatus() == nserag.apiservice.catalog.DocumentStatus.FAILED))
				throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Document processing failed");
			if (matches.stream().anyMatch(d -> d.getStatus() == nserag.apiservice.catalog.DocumentStatus.FETCHED))
				return ResponseEntity.accepted().body(Map.of("message", "still processing"));
			docIds = matches.stream().map(Document::getDocId).toList();
		}
		return ResponseEntity.ok(answerDocuments(docIds, request.question(), (request.fromFiscalYear() == null && (request.jobId() == null || request.jobId().isBlank())) ? TOP_K : Math.max(TOP_K, docIds.size() * 2)));
	}

	public AskResponse answerDocuments(List<String> docIds, String question, int topK) {
		AnswerResponse reply = retrieval.answer(docIds, question, topK);
		return new AskResponse(
				reply.getText(),
				List.copyOf(reply.getRetrievedPagesList()),
				List.copyOf(reply.getCitedPagesList()),
				reply.getFound(),
				reply.getRetrievedSourcesList().stream().map(s -> new AskResponse.Source(s.getDocId(), s.getPage(), s.getChunkId(), s.getExcerpt(), s.getCitationNumber())).toList(),
				reply.getCitedSourcesList().stream().map(s -> new AskResponse.Source(s.getDocId(), s.getPage(), s.getChunkId(), s.getExcerpt(), s.getCitationNumber())).toList());

		// AnswerPublisher goes here once it exists: build the event,
		// publish, return. A broker failure must not fail this response.
	}
}
