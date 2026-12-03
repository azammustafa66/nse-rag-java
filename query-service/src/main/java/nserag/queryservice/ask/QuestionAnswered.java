package nserag.queryservice.ask;

import java.time.Instant;
import java.util.List;

public record QuestionAnswered(
		String docId,
		String question,
		String answer,
		List<Integer> retrievedPages,
		List<Integer> citedPages,
		boolean found,
		Instant answeredAt) {}