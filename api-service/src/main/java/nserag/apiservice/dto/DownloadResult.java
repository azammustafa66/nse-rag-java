package nserag.apiservice.dto;

/** Local file location, byte count, and SHA-256 document ID of a download. */
public record DownloadResult(String path, long sizeBytes, String hash) {
}
