package nserag.queryservice.ask;

import java.util.List;

public record AskResponse(
		String text,
		List<Integer> retrievedPages,
		List<Integer> citedPages,
		boolean found) {}