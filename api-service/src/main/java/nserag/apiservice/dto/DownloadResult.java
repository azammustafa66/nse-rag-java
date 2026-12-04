package nserag.apiservice.dto;

public record DownloadResult(String path, long sizeBytes, String hash) {
}
