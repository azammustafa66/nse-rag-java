package nserag.apiservice.catalog;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import nserag.apiservice.config.SecProperties;
import nserag.apiservice.dto.AnnualReport;
import nserag.apiservice.dto.DownloadResult;
import nserag.apiservice.service.FetchService;
import nserag.apiservice.validator.URLValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@SpringBootTest
@EnabledIfSystemProperty(named = "catalog.postgres.test", matches = "true")
@Transactional
class CatalogPostgresIntegrationTest {
    @Autowired DocumentCatalog catalog;
    @Autowired JdbcTemplate jdbc;

    @Test
    void secDownloadStoresContentOutsidePdfWorkerQueue(@TempDir Path directory) {
        String url = "https://www.sec.gov/Archives/edgar/data/1067491/000119312526270520/infy-20260331.htm";
        SecProperties props = new SecProperties("Test test@example.org", directory, Duration.ofSeconds(5), Duration.ofSeconds(5));
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(url)).andRespond(withSuccess("<html>SEC filing</html>", MediaType.TEXT_HTML));
        FetchService fetch = new FetchService(builder.build(), new URLValidator(), props, catalog);
        AnnualReport report = new AnnualReport("Test", "TESTCAT", 1067491L, "20-F", "0001193125-26-270520",
                LocalDate.of(2026, 6, 15), LocalDate.of(2026, 3, 31), "2026", "infy-20260331.htm", url);
        DownloadResult result = fetch.download(url, report);
        assertEquals("FETCHED", jdbc.queryForObject("SELECT status FROM documents WHERE doc_id = ?", String.class, result.hash()));
        assertEquals("2026", jdbc.queryForObject("SELECT fiscal_year FROM documents WHERE doc_id = ?", String.class, result.hash()));
        assertArrayEquals("<html>SEC filing</html>".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                jdbc.queryForObject("SELECT content FROM sec_filing_files WHERE doc_id = ?", byte[].class, result.hash()));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM document_files WHERE doc_id = ?", Integer.class, result.hash()));
        assertTrue(java.nio.file.Files.exists(Path.of(result.path())));
        server.verify();
    }
}
