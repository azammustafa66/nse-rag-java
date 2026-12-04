package nserag.discovery;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DiscoveryServiceApplicationTests {
    @LocalServerPort int port;
    @Test void servesRegistry() throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/eureka/apps"))
                .header("Accept", "application/json").GET().build();
        assertEquals(200, HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString()).statusCode());
    }

    @Test void acceptsAndReturnsRegisteredInstance() throws Exception {
        String instance = """
                {"instance":{"instanceId":"api-test-1","hostName":"localhost","app":"API-SERVICE",
                "ipAddr":"127.0.0.1","status":"UP","port":{"$":8081,"@enabled":true},
                "securePort":{"$":443,"@enabled":false},"homePageUrl":"http://localhost:8081/",
                "statusPageUrl":"http://localhost:8081/actuator/info","healthCheckUrl":"http://localhost:8081/actuator/health",
                "dataCenterInfo":{"@class":"com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo","name":"MyOwn"}}}
                """;
        var client = HttpClient.newHttpClient();
        String base = "http://localhost:" + port + "/eureka/apps/API-SERVICE";
        var register = HttpRequest.newBuilder(URI.create(base)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(instance)).build();
        assertEquals(204, client.send(register, HttpResponse.BodyHandlers.ofString()).statusCode());
        var lookup = HttpRequest.newBuilder(URI.create(base)).header("Accept", "application/json").GET().build();
        var response = client.send(lookup, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("api-test-1"));
    }
}
