package nserag.apiservice.ask;

import nserag.retrieval.v1.*;
import org.springframework.stereotype.Component;
import java.util.List;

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
	public AnswerResponse answer(List<String> docIds, String question, int topK) {
		AnswerRequest.Builder builder = AnswerRequest.newBuilder()
				.setQuestion(question)
				.setTopK(topK);
		if (docIds.size() == 1) builder.setDocId(docIds.getFirst());
		else builder.addAllDocIds(docIds);
		AnswerRequest request = builder.build();

		return stub.answer(request);
	}
}
