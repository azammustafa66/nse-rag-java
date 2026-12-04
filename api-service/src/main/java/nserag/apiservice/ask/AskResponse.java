package nserag.apiservice.ask;

import java.util.List;

public record AskResponse(
		String text,
		List<Integer> retrievedPages,
		List<Integer> citedPages,
		boolean found,
		List<Source> retrievedSources,
		List<Source> citedSources) {
	public record Source(String docId, int page, String chunkId, String excerpt, int citationNumber) {}
}
