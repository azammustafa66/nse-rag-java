package nserag.apiservice.jobs;

import java.time.LocalDate;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import nserag.apiservice.dto.AnnualReport;
import nserag.apiservice.ask.RetrievalClient;
import nserag.retrieval.v1.AnswerResponse;
import nserag.apiservice.service.ReportDiscoveryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"spring.datasource.url=jdbc:h2:mem:jobs-test;DB_CLOSE_DELAY=-1", "spring.datasource.username=sa", "spring.datasource.password=", "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
class AnswerJobIntegrationTest {
    @LocalServerPort int port;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate db;
    @Autowired AnswerJobService service;
    @MockitoBean ReportDiscoveryService discovery;
    @MockitoBean RetrievalClient retrieval;

    @Test
    void reusesSelectedReportsAndCompletesJob() throws Exception {
        db.execute("CREATE TABLE IF NOT EXISTS answer_jobs (job_id VARCHAR(36) PRIMARY KEY,symbol VARCHAR(20),from_year INT,to_year INT,question TEXT,status VARCHAR(24),total_reports INT DEFAULT 0,downloaded_reports INT DEFAULT 0,ingested_reports INT DEFAULT 0,retry_failed BOOLEAN DEFAULT FALSE,cached_reports INT DEFAULT 0,downloads_finished_at TIMESTAMP,ingestion_finished_at TIMESTAMP,message TEXT,answer_json TEXT,document_ids_json TEXT,created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
        db.update("INSERT INTO documents (doc_id,symbol,fiscal_year,filing_id,object_key,status) VALUES ('hash','AAPL','2025','filing','file','INGESTED')");
        var report = new AnnualReport("Apple", "AAPL", 1, "10-K", "filing", LocalDate.of(2025,11,1), LocalDate.of(2025,9,30), "2025", "test.htm", "https://example.org");
        when(discovery.fetchAnnualReports("AAPL")).thenReturn(List.of(report));
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/report-jobs"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"symbol\":\"AAPL\",\"fromFiscalYear\":2025,\"toFiscalYear\":2025}"))
                .build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(202, response.statusCode());
        String id = mapper.readTree(response.body()).get("jobId").asText();
        AnswerJobService.Job job = null;
        for (int i=0; i<100; i++) {
            job = service.get(id);
            if (List.of("READY", "FAILED").contains(job.status())) break;
            Thread.sleep(50);
        }
        assertNotNull(job);
        assertEquals("READY", job.status(), job.message());
        assertEquals(1, job.downloadedReports());
        assertEquals(1, job.ingestedReports());
        assertTrue(job.ready());
        assertEquals(List.of("hash"), job.documentIds());
        assertEquals(60, job.pollAfterSeconds());
        when(retrieval.answer(eq(List.of("hash")), eq("Revenue?"), anyInt()))
                .thenReturn(AnswerResponse.newBuilder().setText("Revenue answer").setFound(true).build());
        HttpRequest ask = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/ask"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"jobId\":\"" + id + "\",\"question\":\"Revenue?\"}"))
                .build();
        var answer = HttpClient.newHttpClient().send(ask, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, answer.statusCode());
        assertTrue(answer.body().contains("Revenue answer"));
    }

    @Test
    void limitsRequestedRangeToTenInclusiveYears() {
        assertTrue(new AnswerJobRequest("AAPL", 2017, 2026).isRangeValid());
        assertFalse(new AnswerJobRequest("AAPL", 2016, 2026).isRangeValid());
        assertFalse(new AnswerJobRequest("AAPL", 2026, 2017).isRangeValid());
    }
}
