package nserag.apiservice.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import nserag.apiservice.catalog.DocumentCatalog;
import nserag.apiservice.config.SecProperties;
import nserag.apiservice.dto.AnnualReport;
import nserag.apiservice.dto.DownloadRequest;
import nserag.apiservice.dto.DownloadResult;
import nserag.apiservice.exception.InvalidDocumentException;
import nserag.apiservice.exception.UpstreamErrorException;
import nserag.apiservice.validator.URLValidator;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/** Validates, downloads, hashes, and records SEC HTML or text filings for ingestion. */
@Service
@RequiredArgsConstructor
public class FetchService {
    private static final int MAX_BYTES = 200 * 1024 * 1024;
    private final RestClient client;
    private final URLValidator validator;
    private final SecProperties props;
    private final DocumentCatalog catalog;

    /** Downloads a caller-specified SEC archive URL and records the supplied metadata. */
    public DownloadResult download(DownloadRequest request) {
        return download(request.url(), request.symbol(), request.fiscalYear(), request.filingId(), request.publishedAt());
    }

    /** Downloads a discovered report; a report date is required to identify its fiscal year. */
    public DownloadResult download(String url, AnnualReport report) {
        if (report.fiscalYear() == null)
            throw new IllegalArgumentException("SEC filing has no report date; fiscal year is unknown");
        var published = report.filingDate() == null ? null : report.filingDate().atStartOfDay().atOffset(ZoneOffset.UTC);
        return download(url, report.symbol(), report.fiscalYear(), report.accessionNumber(), published);
    }

    private DownloadResult download(String url, String symbol, String fiscalYear, String filingId,
                                    java.time.OffsetDateTime publishedAt) {
        URI uri = validator.validate(url);
        String path = uri.getPath().toLowerCase(Locale.ROOT);
        String extension = path.endsWith(".htm") ? ".htm" : path.endsWith(".html") ? ".html" : path.endsWith(".txt") ? ".txt" : null;
        if (extension == null) throw new InvalidDocumentException("SEC filing must be HTML or text");
        byte[] data = fetch(uri);
        if (data.length == 0) throw new InvalidDocumentException("SEC returned an empty filing");
        String hash;
        try { hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data)); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
        Path file = save(hash, extension, data);
        var result = new DownloadResult(file.toString(), data.length, hash);
        catalog.recordSec(result, symbol, fiscalYear, filingId, publishedAt,
                extension.equals(".txt") ? "text/plain" : "text/html", data);
        return result;
    }

    private byte[] fetch(URI start) {
        URI current = start;
        for (int i = 0; i <= 5; i++) {
            URI target = current;
            FetchResult result = client.get().uri(target).exchange((request, response) -> {
                int code = response.getStatusCode().value();
                // Never let the HTTP client follow a redirect without checking its destination.
                if (code >= 300 && code < 400) {
                    String location = response.getHeaders().getFirst("Location");
                    if (location == null) throw new InvalidDocumentException("SEC redirect has no location");
                    return new FetchResult(null, validator.validate(target.resolve(location).toString()));
                }
                if (code >= 400) throw new UpstreamErrorException(code, target.toString());
                byte[] body = response.getBody().readNBytes(MAX_BYTES + 1);
                if (body.length > MAX_BYTES) throw new InvalidDocumentException("SEC filing exceeds 200 MB");
                return new FetchResult(body, null);
            });
            if (result.data() != null) return result.data();
            current = result.redirect();
        }
        throw new InvalidDocumentException("Too many SEC redirects");
    }

    private Path save(String hash, String extension, byte[] data) {
        Path temporary = null;
        try {
            Files.createDirectories(props.storageDir());
            Path file = props.storageDir().resolve(hash + extension);
            if (Files.exists(file)) return file;
            temporary = Files.createTempFile(props.storageDir(), hash, ".part");
            Files.write(temporary, data);
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE);
            return file;
        } catch (IOException ex) { throw new UncheckedIOException("Could not save SEC filing", ex); }
        finally { if (temporary != null) try { Files.deleteIfExists(temporary); } catch (IOException ignored) {} }
    }

    private record FetchResult(byte[] data, URI redirect) {}
}
