package nserag.apiservice.controller;

import lombok.RequiredArgsConstructor;
import nserag.apiservice.dto.AnnualReport;
import nserag.apiservice.dto.DownloadResult;
import nserag.apiservice.dto.sec.SecSubmissions;
import nserag.apiservice.service.FetchService;
import nserag.apiservice.service.ReportDiscoveryService;
import nserag.apiservice.catalog.DocumentRepository;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.time.OffsetDateTime;

/** Exposes SEC filing discovery, downloads, and catalogue status by ticker. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportDiscoveryService reportService;
    private final FetchService fetchService;
    private final DocumentRepository documents;

    @GetMapping("/{symbol}/status")
    public List<DocumentProgress> status(@PathVariable String symbol) {
        return documents.findBySymbol(symbol.trim().toUpperCase(Locale.ROOT)).stream()
                .map(d -> new DocumentProgress(d.getDocId(), d.getFiscalYear(), d.getFilingId(),
                        d.getPublishedAt(), d.getStatus().name())).toList();
    }

    /** Returns recent SEC submissions before annual-filing filtering. */
    @GetMapping("/{symbol}/raw")
    public SecSubmissions fetchRawReport(@PathVariable String symbol) {
        return reportService.fetchRaw(symbol);
    }

    @GetMapping("/{symbol}")
    public List<AnnualReport> fetchReports(@PathVariable String symbol) {
        return reportService.fetchAnnualReports(symbol);
    }

    /** Downloads one discovered filing by SEC accession number. */
    @PostMapping("/{symbol}/download")
    public DownloadResult downloadReports(@PathVariable String symbol, @RequestParam String filingId) {
        AnnualReport report = reportService.findReport(symbol, filingId);
        return fetchService.download(report.url(), report);
    }

    /** Downloads each discovered report and reports individual failures. */
    @PostMapping("/{symbol}/download-all")
    public List<BatchDownload> downloadAll(@PathVariable String symbol) {
        List<BatchDownload> results = new ArrayList<>();
        for (AnnualReport report : reportService.fetchAnnualReports(symbol)) {
            if (report.fiscalYear() == null) {
                results.add(new BatchDownload(report.accessionNumber(), null, null,
                        "SEC did not provide a report date; fiscal year is unknown"));
                continue;
            }
            try {
                results.add(new BatchDownload(report.accessionNumber(), report.fiscalYear(),
                        fetchService.download(report.url(), report), null));
            } catch (Exception ex) {
                results.add(new BatchDownload(report.accessionNumber(), report.fiscalYear(), null,
                        "Download failed; see server logs"));
                org.slf4j.LoggerFactory.getLogger(ReportController.class)
                        .warn("Could not download {} for {}", report.accessionNumber(), symbol, ex);
            }
        }
        return results;
    }

    public record BatchDownload(String filingId, String financialYear, DownloadResult document, String error) {}
    public record DocumentProgress(String docId, String fiscalYear, String filingId,
                                   OffsetDateTime publishedAt, String status) {}
}
