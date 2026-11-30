package nserag.fetchservice.service;

import lombok.RequiredArgsConstructor;
import nserag.fetchservice.config.NSEProperties;
import nserag.fetchservice.dto.DownloadResult;
import nserag.fetchservice.exception.InvalidDocumentException;
import nserag.fetchservice.exception.NSEAccessDeniedException;
import nserag.fetchservice.validator.URLValidator;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class FetchService {

    private final RestClient client;
    private final URLValidator validator;
    private final NSEProperties props;

    private static final byte[] PDF_MARKER = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    public DownloadResult download(String url) {
        URI uri = validator.validate(url);
        byte[] content = client.get()
                .uri(uri)
                .retrieve()
                .onStatus(status -> status.value() == 401 || status.value() == 403, (request, response) -> {
                    throw new NSEAccessDeniedException("NSE denied access: " + response.getStatusCode() + " for " + url);
                })
                .body(byte[].class);

        if (content == null || content.length == 0) {
            throw new InvalidDocumentException("Empty Response from " + url);
        }
        if (!looksLikePDF(content)) {
            throw new InvalidDocumentException("Not a PDF " + url);
        }

        String hash = sha256(content);
        Path file = save(hash, content);
        return new DownloadResult(file.toString(), content.length, hash);
    }

    private boolean looksLikePDF(byte[] content) {
        int searchLimit = Math.min(content.length, 1024);

        for (int i = 0; i + PDF_MARKER.length <= searchLimit; i++) {
            boolean matches = true;
            for (int j = 0; j < PDF_MARKER.length; j++) {
                if (content[i + j] != PDF_MARKER[j]) {
                    matches = false;
                    break;
                }
            }
            if (matches) return true;
        }

        return false;
    }

    private String sha256(byte[] content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(content);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }

    private Path save(String hash, byte[] content) {
        Path temp = null;

        try {
            Path folder = props.storageDir();
            Files.createDirectories(folder);
            Path file = folder.resolve(hash + ".pdf");

            if (Files.exists(file)) return file;

            temp = Files.createTempFile(folder, hash, ".part");
            Files.write(temp, content);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE);
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException("Could not save file for hash " + hash, e);
        } finally {
            try {
                if (temp != null) Files.deleteIfExists(temp);
            } catch (IOException ignored) {

            }
        }
    }
}
