package nserag.queryservice.ask;

import nserag.retrieval.v1.*;
import org.springframework.stereotype.Component;

@Component
public class RetrievalClient {

	private final RetrievalGrpc.RetrievalBlockingStub stub;

	RetrievalClient(RetrievalGrpc.RetrievalBlockingStub stub) {
		this.stub = stub;
	}

	/**
	 * Hybrid retrieval over the Python service. Returns the chunks in
	 * fused rank order, the best first.
	 */
	public AnswerResponse answer(String docId, String question, int topK) {
		AnswerRequest request = AnswerRequest.newBuilder()
				.setDocId(docId)
				.setQuestion(question)
				.setTopK(topK)
				.build();

		return stub.answer(request);
	}
}