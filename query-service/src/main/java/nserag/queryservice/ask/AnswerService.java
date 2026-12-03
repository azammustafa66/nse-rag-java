package nserag.queryservice.ask;

import java.util.List;

import nserag.retrieval.v1.AnswerResponse;
import org.springframework.stereotype.Service;

@Service
public class AnswerService {

	private static final int TOP_K = 5;

	private final RetrievalClient retrieval;

	AnswerService(RetrievalClient retrieval) {
		this.retrieval = retrieval;
	}

	/**
	 * Answers a question against a stored document.
	 *
	 * <p>Retrieval and generation both happen in the Python service. This
	 * maps its protobuf reply onto the HTTP contract.
	 */
	public AskResponse answer(AskRequest request) {
		AnswerResponse reply = retrieval.answer(
				request.docId(), request.question(), TOP_K);

		return new AskResponse(
				reply.getText(),
				List.copyOf(reply.getRetrievedPagesList()),
				List.copyOf(reply.getCitedPagesList()),
				reply.getFound());

		// AnswerPublisher goes here once it exists: build the event,
		// publish, return. A broker failure must not fail this response.
	}
}