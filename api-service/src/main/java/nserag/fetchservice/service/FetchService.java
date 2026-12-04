package nserag.fetchservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import nserag.fetchservice.config.NSEProperties;
import nserag.fetchservice.dto.DownloadResult;
import nserag.fetchservice.exception.DisallowedUrlException;
import nserag.fetchservice.exception.InvalidDocumentException;
import nserag.fetchservice.exception.NSEAccessDeniedException;
import nserag.fetchservice.exception.UpstreamErrorException;
import nserag.fetchservice.validator.URLValidator;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
@RequiredArgsConstructor
@Slf4j
public class FetchService {

    private final RestClient client;
    private final URLValidator validator;
    private final NSEProperties props;

    private static final byte[] PDF_MARKER = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] ZIP_MARKER = {0x50, 0x4B, 0x03, 0x04};
    private static final int MAX_REDIRECTS = 5;
    private static final int MAX_PDF_BYTES = 200 * 1024 * 1024;

    public DownloadResult download(String url) {
        URI uri = validator.validate(url);
        byte[] content = fetchFollowingRedirects(uri);

        if (content.length == 0) {
            throw new InvalidDocumentException("Empty Response from " + url);
        }
        if (isZip(content)) {
            content = extractPdfFromZip(content);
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
            // At position i: are the next 5 bytes equal to the marker? (both ranges are 5 long)
            if (Arrays.equals(content, i, i + PDF_MARKER.length, PDF_MARKER, 0, PDF_MARKER.length)) {
                return true;
            }
        }
        return false;
    }

    private boolean isZip(byte[] content) {
        if (content.length < ZIP_MARKER.length) return false;
        return Arrays.equals(content, 0, ZIP_MARKER.length, ZIP_MARKER, 0, ZIP_MARKER.length);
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

    private byte[] fetchFollowingRedirects(URI start) {
        URI current = start;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            final URI target = current;
            FetchResult result = client.get()
                    .uri(target)
                    .exchange((request, response) -> {
                        HttpStatusCode status = response.getStatusCode();
                        if (status.value() == 401 || status.value() == 403) {
                            throw new NSEAccessDeniedException("NSE denied access : " + status + " for " + target);
                        }
                        if (status.is3xxRedirection()) {
                            String location = response.getHeaders().getFirst("Location");
                            if (location == null) {
                                throw new InvalidDocumentException("Redirect without a location header from " + target);
                            }

                            URI next = target.resolve(location);
                            try {
                                validator.validate(next.toString());
                            } catch (DisallowedUrlException e) {
                                throw new InvalidDocumentException("Disallowed URL " + next);
                            }

                            log.info("Following redirect from " + target + " to " + next);
                            return FetchResult.redirect(next);
                        }

                        if (status.isError()) {
                            throw new UpstreamErrorException(status.value(), target.toString());
                        }

                        return FetchResult.parse(response.getBody().readAllBytes());
                    });

            if (result.body() != null) {
                return result.body();
            }
            current = result.redirectTo();
        }

        throw new InvalidDocumentException("Too many redirects " + start);
    }

    private byte[] extractPdfFromZip(byte[] zipBytes) {
        List<String> pdfs = listPdfEntries(zipBytes);
        String chosen = choosePdf(pdfs);
        return readEntry(zipBytes, chosen);
    }

    private List<String> listPdfEntries(byte[] zipBytes) {
        List<String> pdfs = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                boolean isPDF = name.toLowerCase(Locale.ROOT).endsWith(".pdf");
                boolean isMacJunk = name.startsWith("__MACOSX/");
                if (!entry.isDirectory() && isPDF && !isMacJunk) {
                    pdfs.add(name);
                }
            }
        } catch (IOException e) {
            throw new InvalidDocumentException("Corrupt Zip " + e.getMessage());
        }
        return pdfs;
    }

    private byte[] readEntry(byte[] zipBytes, String wanted) {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.getName().equals(wanted)) {
                    byte[] bytes = zip.readNBytes(MAX_PDF_BYTES + 1);
                    if (bytes.length > MAX_PDF_BYTES) {
                        throw new InvalidDocumentException("PDF inside ZIP is larger than 200 MB, refusing");
                    }
                    return bytes;
                }
            }
        } catch (Exception e) {
            throw new InvalidDocumentException("Corrupt ZIP " + e.getMessage());
        }

        throw new InvalidDocumentException("Entry not found on second read: " + wanted);
    }

    private String choosePdf(List<String> pdfs) {
        if (pdfs.isEmpty()) {
            throw new InvalidDocumentException("No pdfs found in ZIP");
        }
        if (pdfs.size() == 1) {
            return pdfs.getFirst();
        }

        List<String> candidates = new ArrayList<>();
        for (String name : pdfs) {
            String lower = name.toLowerCase(Locale.ROOT);
            boolean looksLikeReport = lower.contains("annual") || lower.contains("integrated") || lower.startsWith("ar_");
            boolean looksLikeNotice = lower.contains("notice") || lower.contains("agm");
            if (looksLikeReport && !looksLikeNotice) {
                candidates.add(name);
            }
        }

        if (candidates.size() == 1) {
            return candidates.getFirst();
        }

        throw new InvalidDocumentException("Multiple pdfs found in ZIP, no single PDF found");
    }

    private record FetchResult(byte[] body, URI redirectTo) {
        static FetchResult parse(byte[] body) {
            return new FetchResult(body, null);
        }

        static FetchResult redirect(URI next) {
            return new FetchResult(null, next);
        }
    }
}