package nserag.apiservice.controller;

import java.util.List;
import java.time.LocalDate;
import nserag.apiservice.catalog.DocumentRepository;
import nserag.apiservice.dto.AnnualReport;
import nserag.apiservice.dto.DownloadResult;
import nserag.apiservice.service.FetchService;
import nserag.apiservice.service.ReportDiscoveryService;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReportControllerTest {
    @Test
    void batchContinuesWhenOneReportFails() {
        ReportDiscoveryService discovery = mock(ReportDiscoveryService.class);
        FetchService fetch = mock(FetchService.class);
        var controller = new ReportController(discovery, fetch, mock(DocumentRepository.class));
        var first = new AnnualReport("Company", "INFY", 1067491L, "20-F", "first", LocalDate.of(2024, 6, 1), LocalDate.of(2024, 3, 31), "2024", "first.htm", "https://example.com/first");
        var second = new AnnualReport("Company", "INFY", 1067491L, "20-F", "second", LocalDate.of(2025, 6, 1), LocalDate.of(2025, 3, 31), "2025", "second.htm", "https://example.com/second");
        when(discovery.fetchAnnualReports("INFY")).thenReturn(List.of(first, second));
        when(fetch.download(first.url(), first)).thenThrow(new IllegalStateException("upstream"));
        when(fetch.download(second.url(), second)).thenReturn(new DownloadResult("report.pdf", 10, "hash"));
        var result = controller.downloadAll("INFY");
        assertEquals(2, result.size());
        assertNotNull(result.get(0).error());
        assertEquals("hash", result.get(1).document().hash());
    }
}
