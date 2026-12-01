package nserag.fetchservice.controller;

import lombok.RequiredArgsConstructor;
import nserag.fetchservice.dto.AnnualReport;
import nserag.fetchservice.dto.nse.NSEAnnualReport;
import nserag.fetchservice.service.ReportDiscoveryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportDiscoveryService reportService;

    @GetMapping("/{symbol}/raw")
    public List<NSEAnnualReport> fetchRawReport(@PathVariable String symbol) {
        return reportService.fetchRaw(symbol);
    }

    @GetMapping("/{symbol}")
    public List<AnnualReport> fetchReports(@PathVariable String symbol) {
        return reportService.fetchAnnualReports(symbol);
    }
}
