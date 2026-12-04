package nserag.apiservice.ask;

import java.util.List;

/** Answer text and the retrieved and cited passages used to ground it. */
public record AskResponse(
		String text,
		List<Integer> retrievedPages,
		List<Integer> citedPages,
		boolean found,
		List<Source> retrievedSources,
		List<Source> citedSources) {
	/** A numbered passage; page zero denotes an unpaginated SEC filing. */
	public record Source(String docId, int page, String chunkId, String excerpt, int citationNumber) {}
}
