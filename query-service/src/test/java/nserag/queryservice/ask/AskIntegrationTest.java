package nserag.queryservice.ask;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AskIntegrationTest {
    private static Server retrieval;

    @LocalServerPort
    int port;

    @DynamicPropertySource
    static void configureRetrieval(DynamicPropertyRegistry registry) throws IOException {
        retrieval = ServerBuilder.forPort(0).addService(new RetrievalGrpc.RetrievalImplBase() {
            @Override
            public void answer(AnswerRequest request, StreamObserver<AnswerResponse> observer) {
                observer.onNext(AnswerResponse.newBuilder()
                        .setText(request.getDocId() + ": " + request.getQuestion())
                        .addRetrievedPages(12).addCitedPages(12).setFound(true).build());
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
    }
}
