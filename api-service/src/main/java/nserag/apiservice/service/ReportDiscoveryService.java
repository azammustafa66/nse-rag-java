package nserag.apiservice.service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import nserag.apiservice.dto.AnnualReport;
import nserag.apiservice.dto.sec.SecSubmissions;
import nserag.apiservice.dto.sec.SecTicker;
import nserag.apiservice.dto.sec.SubmissionRows;
import nserag.apiservice.exception.ReportNotFoundException;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/** Resolves tickers and reads current and historical SEC submissions. */
@Service
public class ReportDiscoveryService {
    private static final String TICKERS_URL = "https://www.sec.gov/files/company_tickers.json";
    private static final String SUBMISSIONS = "https://data.sec.gov/submissions/";
    private static final Set<String> ANNUAL_FORMS = Set.of("10-K", "10-K/A", "20-F", "20-F/A", "40-F", "40-F/A");
    private final RestClient client;
    private volatile Map<String, SecTicker> tickers;
    private volatile long tickerRefreshAt;

    public ReportDiscoveryService(RestClient client) { this.client = client; }

    /** Returns the current SEC submissions document for a ticker. */
    public SecSubmissions fetchRaw(String symbol) {
        SecTicker ticker = resolve(symbol);
        return require(client.get().uri(SUBMISSIONS + "CIK%010d.json".formatted(ticker.cik()))
                .retrieve().body(SecSubmissions.class), "SEC submissions response is empty");
    }

    /** Returns annual filings from both recent submissions and linked history files. */
    public List<AnnualReport> fetchAnnualReports(String symbol) {
        SecTicker ticker = resolve(symbol);
        SecSubmissions submissions = fetchRaw(ticker.ticker());
        if (submissions.filings() == null || submissions.filings().recent() == null)
            throw new IllegalStateException("SEC submissions response lacks recent filings");
        List<AnnualReport> reports = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        append(reports, seen, submissions.filings().recent(), ticker, submissions.name());
        if (submissions.filings().files() != null) {
            for (var file : submissions.filings().files()) {
                if (file.name() == null || !file.name().matches("CIK\\d{10}-submissions-\\d+\\.json"))
                    throw new IllegalStateException("Invalid SEC submissions history filename");
                var history = require(client.get().uri(SUBMISSIONS + file.name()).retrieve()
                        .body(SubmissionRows.class), "SEC history response is empty");
                append(reports, seen, history, ticker, submissions.name());
            }
        }
        return reports;
    }

    /** Finds a filing by its SEC accession number. */
    public AnnualReport findReport(String symbol, String filingId) {
        return fetchAnnualReports(symbol).stream().filter(r -> r.accessionNumber().equals(filingId))
                .findFirst().orElseThrow(() -> new ReportNotFoundException("SEC filing not found: " + filingId));
    }

    private SecTicker resolve(String symbol) {
        if (symbol == null || !symbol.trim().matches("[A-Za-z0-9.-]{1,20}"))
            throw new IllegalArgumentException("Invalid ticker symbol");
        long now = System.currentTimeMillis();
        if (tickers == null || now >= tickerRefreshAt) {
            synchronized (this) {
                if (tickers == null || now >= tickerRefreshAt) {
                    tickers = Map.copyOf(require(client.get().uri(TICKERS_URL).retrieve()
                            .body(new ParameterizedTypeReference<Map<String, SecTicker>>() {}), "SEC ticker response is empty"));
                    tickerRefreshAt = now + 24 * 60 * 60 * 1000L;
                }
            }
        }
        String target = symbol.trim().toUpperCase(Locale.ROOT);
        return tickers.values().stream().filter(t -> target.equalsIgnoreCase(t.ticker())).findFirst()
                .orElseThrow(() -> new ReportNotFoundException("SEC ticker not found: " + target));
    }

    private static void append(List<AnnualReport> out, Set<String> seen, SubmissionRows rows,
                               SecTicker ticker, String company) {
        if (rows.form() == null || rows.accessionNumber() == null || rows.filingDate() == null
                || rows.form().size() != rows.accessionNumber().size() || rows.form().size() != rows.filingDate().size())
            throw new IllegalStateException("SEC filing arrays have inconsistent lengths");
        for (int i = 0; i < rows.form().size(); i++) {
            String form = rows.form().get(i);
            if (!ANNUAL_FORMS.contains(form)) continue;
            String accession = rows.accessionNumber().get(i);
            if (accession == null || !accession.matches("\\d{10}-\\d{2}-\\d{6}"))
                throw new IllegalStateException("Invalid SEC accession number");
            if (!seen.add(accession)) continue;
            String primary = valueAt(rows.primaryDocument(), i);
            if (primary != null && !primary.isBlank() && !primary.matches("[A-Za-z0-9._-]+"))
                throw new IllegalStateException("Invalid SEC primary document filename");
            LocalDate filingDate = date(rows.filingDate().get(i));
            LocalDate reportDate = date(valueAt(rows.reportDate(), i));
            String url = "https://www.sec.gov/Archives/edgar/data/" + ticker.cik() + "/";
            // Older filings may lack a primary document; SEC exposes the complete submission text.
            url += primary == null || primary.isBlank() ? accession + ".txt"
                    : accession.replace("-", "") + "/" + primary;
            out.add(new AnnualReport(company, ticker.ticker(), ticker.cik(), form, accession, filingDate,
                    reportDate, reportDate == null ? null : Integer.toString(reportDate.getYear()), primary, url));
        }
    }

    private static String valueAt(List<String> list, int index) {
        return list != null && index < list.size() ? list.get(index) : null;
    }
    private static LocalDate date(String value) {
        if (value == null || value.isBlank()) return null;
        try { return LocalDate.parse(value); }
        catch (DateTimeParseException ex) { throw new IllegalStateException("Invalid date in SEC response", ex); }
    }
    private static <T> T require(T value, String message) {
        if (value == null) throw new IllegalStateException(message);
        return value;
    }
}
