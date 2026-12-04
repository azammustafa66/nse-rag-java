package nserag.apiservice.ask;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.stub.StreamObserver;
import nserag.retrieval.v1.AnswerRequest;
import nserag.retrieval.v1.AnswerResponse;
import nserag.retrieval.v1.RetrievalGrpc;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.junit.jupiter.api.BeforeEach;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {"spring.datasource.url=jdbc:h2:mem:api-test;DB_CLOSE_DELAY=-1", "spring.datasource.username=sa", "spring.datasource.password=", "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
class AskIntegrationTest {
    private static Server retrieval;

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void clearDocuments() {
        jdbc.update("DELETE FROM documents");
    }

    @DynamicPropertySource
    static void configureRetrieval(DynamicPropertyRegistry registry) throws IOException {
        retrieval = ServerBuilder.forPort(0).addService(new RetrievalGrpc.RetrievalImplBase() {
            @Override
            public void answer(AnswerRequest request, StreamObserver<AnswerResponse> observer) {
                observer.onNext(AnswerResponse.newBuilder()
                        .setText((request.getDocIdsCount() == 0 ? request.getDocId()
                                : String.join(",", request.getDocIdsList())) + ": " + request.getQuestion())
                        .addRetrievedPages(12).addCitedPages(12).setFound(true)
                        .addCitedSources(nserag.retrieval.v1.DocumentPage.newBuilder()
                                .setDocId("report").setPage(12).setChunkId("report:12:0")
                                .setExcerpt("Revenue passage").setCitationNumber(1)).build());
                observer.onCompleted();
            }
        }).build().start();
        registry.add("spring.grpc.client.channel.retrieval.target",
                () -> "static://localhost:" + retrieval.getPort());
    }

    @AfterAll
    static void stopRetrieval() {
        if (retrieval != null) retrieval.shutdownNow();
    }

    @Test
    void asksRetrievalServiceAndReturnsItsAnswer() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/ask"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"docId\":\"report\",\"question\":\"Revenue?\"}"))
                .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("report: Revenue?"));
        assertTrue(response.body().contains("\"citedPages\":[12]"));
        assertTrue(response.body().contains("\"found\":true"));
        assertTrue(response.body().contains("\"chunkId\":\"report:12:0\""));
        assertTrue(response.body().contains("\"citationNumber\":1"));
        assertTrue(response.body().contains("Revenue passage"));
    }

    private HttpResponse<String> ask(String json) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/ask"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private void document(String id, String status, String publishedAt) {
        jdbc.update("INSERT INTO documents (doc_id, symbol, fiscal_year, published_at, object_key, status) VALUES (?, 'INFY', '2025', ?, ?, ?)",
                id, java.sql.Timestamp.valueOf(publishedAt), id + ".pdf", status);
    }

    @Test
    void resolvesDocumentAndReturnsStatus() throws Exception {
        String body = "{\"symbol\":\"infy\",\"fiscalYear\":2025,\"question\":\"Revenue?\"}";
        assertEquals(404, ask(body).statusCode());
        document("older", "INGESTED", "2025-01-01 00:00:00");
        document("newest", "FETCHED", "2025-02-01 00:00:00");
        HttpResponse<String> pending = ask(body);
        assertEquals(202, pending.statusCode());
        assertTrue(pending.body().contains("still processing"));
        jdbc.update("UPDATE documents SET status = 'FAILED' WHERE doc_id = 'newest'");
        assertEquals(502, ask(body).statusCode());
        jdbc.update("UPDATE documents SET status = 'INGESTED' WHERE doc_id = 'newest'");
        HttpResponse<String> answer = ask(body);
        assertEquals(200, answer.statusCode());
        assertTrue(answer.body().contains("newest: Revenue?"));
    }

    @Test
    void requiresEitherDocumentIdOrSymbolAndYear() throws Exception {
        assertEquals(400, ask("{\"question\":\"Revenue?\"}").statusCode());
    }

    @Test
    void companyQuestionUsesAllIngestedReports() throws Exception {
        document("first", "INGESTED", "2025-01-01 00:00:00");
        document("second", "INGESTED", "2025-02-01 00:00:00");
        HttpResponse<String> answer = ask("{\"symbol\":\"INFY\",\"question\":\"Revenue?\"}");
        assertEquals(200, answer.statusCode());
        assertTrue(answer.body().contains("first"));
        assertTrue(answer.body().contains("second"));
    }

    @Test
    void rangeExcludesFailedOlderFilingsAndKeepsSelectedStatusChecks() throws Exception {
        jdbc.update("INSERT INTO documents (doc_id, symbol, fiscal_year, status) VALUES ('old', 'AAPL', '2012', 'FAILED')");
        jdbc.update("INSERT INTO documents (doc_id, symbol, fiscal_year, status) VALUES ('recent', 'AAPL', '2025', 'INGESTED')");
        String body = "{\"symbol\":\"AAPL\",\"fromFiscalYear\":2017,\"toFiscalYear\":2026,\"question\":\"Revenue?\"}";
        HttpResponse<String> answer = ask(body);
        assertEquals(200, answer.statusCode());
        assertTrue(answer.body().contains("recent: Revenue?"));
        jdbc.update("UPDATE documents SET status = 'FAILED' WHERE doc_id = 'recent'");
        assertEquals(502, ask(body).statusCode());
        assertEquals(400, ask("{\"symbol\":\"AAPL\",\"fromFiscalYear\":2026,\"toFiscalYear\":2017,\"question\":\"Revenue?\"}").statusCode());
    }
}
