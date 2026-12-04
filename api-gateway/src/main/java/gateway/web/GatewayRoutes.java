package gateway.web;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.function.HandlerFilterFunction;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;
import static org.springframework.cloud.gateway.server.mvc.filter.LoadBalancerFilterFunctions.lb;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;
import static org.springframework.web.servlet.function.RequestPredicates.path;

/** Routes public API paths through discovery and records upstream failures in a circuit breaker. */
@Configuration
class GatewayRoutes {

    @Bean
    RouterFunction<ServerResponse> apiRoutes(CircuitBreakerRegistry registry) {
        CircuitBreaker breaker = registry.circuitBreaker("apiService");
        HandlerFilterFunction<ServerResponse, ServerResponse> circuit = (request, next) -> {
            if (!breaker.tryAcquirePermission()) return unavailable();
            long start = System.nanoTime();
            try {
                ServerResponse response = next.handle(request);
                int status = response.statusCode().value();
                // Keep application 202/404/502 responses intact; they can describe valid job states.
                if (status == 500 || status == 503 || status == 504)
                    breaker.onError(System.nanoTime() - start, TimeUnit.NANOSECONDS, new UpstreamFailure(status));
                else breaker.onSuccess(System.nanoTime() - start, TimeUnit.NANOSECONDS);
                return response;
            } catch (Exception ex) {
                breaker.onError(System.nanoTime() - start, TimeUnit.NANOSECONDS, ex);
                return unavailable();
            }
        };
        return route("api-service")
                .route(path("/api/**").or(path("/ask")), http())
                .filter(circuit)
                .filter(lb("api-service"))
                .build();
    }

    private static ServerResponse unavailable() {
        return ServerResponse.status(503).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(Map.of("title", "Service Unavailable", "status", 503,
                        "detail", "The API service is temporarily unavailable. Please try again shortly."));
    }

    private static final class UpstreamFailure extends RuntimeException {
        UpstreamFailure(int status) { super("API service returned HTTP " + status); }
    }
}
