package nserag.fetchservice.controller;

import lombok.RequiredArgsConstructor;
import nserag.fetchservice.dto.AnnualReport;
import nserag.fetchservice.dto.DownloadRequest;
import nserag.fetchservice.dto.DownloadResult;
import nserag.fetchservice.dto.nse.NSEAnnualReport;
import nserag.fetchservice.service.FetchService;
import nserag.fetchservice.service.ReportDiscoveryService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportDiscoveryService reportService;
    private final FetchService fetchService;

    @GetMapping("/{symbol}/raw")
    public List<NSEAnnualReport> fetchRawReport(@PathVariable String symbol) {
        return reportService.fetchRaw(symbol);
    }

    @GetMapping("/{symbol}")
    public List<AnnualReport> fetchReports(@PathVariable String symbol) {
        return reportService.fetchAnnualReports(symbol);
    }

    @PostMapping("/{symbol}/download")
    public DownloadResult downloadReports(@PathVariable String symbol, @RequestParam String filingId) {
        AnnualReport report = reportService.findReport(symbol, filingId);
        return fetchService.download(report.url());
    }
}
