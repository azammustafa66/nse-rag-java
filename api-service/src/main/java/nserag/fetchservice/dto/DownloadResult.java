package nserag.fetchservice.dto;

public record DownloadResult(String path, long sizeBytes, String hash) {
}
