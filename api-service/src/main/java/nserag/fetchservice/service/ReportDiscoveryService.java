package nserag.fetchservice.service;

import lombok.RequiredArgsConstructor;
import nserag.fetchservice.dto.AnnualReport;
import nserag.fetchservice.dto.nse.NSEAnnualReport;
import nserag.fetchservice.dto.nse.NSEReportsResponse;
import nserag.fetchservice.exception.InvalidDocumentException;
import nserag.fetchservice.exception.NSEAccessDeniedException;
import nserag.fetchservice.exception.ReportNotFoundException;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.*;


@Service
@RequiredArgsConstructor
public class ReportDiscoveryService {

    private final RestClient client;

    private static final DateTimeFormatter NSE_DATE_TIME = new DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern("dd-MMM-yyyy HH:mm:ss")
            .toFormatter(Locale.ENGLISH);

    public List<NSEAnnualReport> fetchRaw(String symbol) {
        NSEReportsResponse result = client.get()
                .uri(uriBuilder -> uriBuilder.path("/api/annual-reports")
                        .queryParam("index", "equities")
                        .queryParam("symbol", symbol)
                        .build())
                .retrieve()
                .onStatus(status -> status.value() == 401 || status.value() == 403,
                        (request, response) -> {
                            throw new NSEAccessDeniedException(
                                    "NSE denied access to annual reports: " + response.getStatusCode());
                        })
                // Any redirect = fail loudly. We can't follow it here, and silently
                // continuing would return "no reports".
                .onStatus(HttpStatusCode::is3xxRedirection, (request, response) -> {
                    throw new InvalidDocumentException("NSE annual-reports API redirected to "
                            + response.getHeaders().getFirst("Location")
                            + ", so check base-url in application.yml");
                })
                .body(NSEReportsResponse.class);

        if (result == null || result.data() == null) {
            return List.of();
        }

        return result.data();
    }

    public List<AnnualReport> fetchAnnualReports(String symbol) {
        List<AnnualReport> reports = new ArrayList<>();
        for (NSEAnnualReport report : fetchRaw(symbol)) {
            toAnnualReport(symbol, report).ifPresent(reports::add);
        }

        Map<String, AnnualReport> latest = new LinkedHashMap<>();
        for (AnnualReport report : reports) {
            String id = report.filingId();
            if (!latest.containsKey(id)) {
                latest.put(id, report);
            } else {
                AnnualReport existing = latest.get(id);
                latest.put(id, pickLatest(existing, report));
            }
        }

        return new ArrayList<>(latest.values());
    }

    public AnnualReport findReport(String symbol, String filingId) {
        for (AnnualReport report : fetchAnnualReports(symbol)) {
            if (report.filingId().equalsIgnoreCase(filingId)) {
                return report;
            }
        }

        throw new ReportNotFoundException("No report found for " + symbol + " with " + filingId);
    }

    private static Optional<AnnualReport> toAnnualReport(String symbol, NSEAnnualReport raw) {
        int fromYear, toYear;
        try {
            fromYear = Integer.parseInt(raw.fromYr());
            toYear = Integer.parseInt(raw.toYr());
        } catch (NumberFormatException e) {
            return Optional.empty();
        }

        String companyName = raw.companyName();
        String financialYear = "FY " + String.format("%02d", fromYear % 100) + "-" + String.format("%02d", toYear % 100);
        String filingId = symbol.toLowerCase(Locale.ROOT) + "-" + fromYear + "-" + toYear;
        String submissionType = raw.submissionType();
        LocalDateTime publishedAt = parseDisseminationDateTime(raw.disseminationDateTime());
        String url = raw.url();

        return Optional.of(new AnnualReport(
                companyName,
                symbol,
                filingId,
                fromYear,
                toYear,
                financialYear,
                submissionType,
                publishedAt,
                url
        ));
    }

    private static AnnualReport pickLatest(AnnualReport a, AnnualReport b) {
        LocalDateTime timeA = a.publishedAt();
        LocalDateTime timeB = b.publishedAt();

        if (timeB == null) return a;
        if (timeA == null) return b;

        return timeB.isAfter(timeA) ? b : a;
    }

    private static LocalDateTime parseDisseminationDateTime(String text) {
        if (text == null || text.isEmpty()) return null;

        try {
            return LocalDateTime.parse(text.trim(), NSE_DATE_TIME);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
