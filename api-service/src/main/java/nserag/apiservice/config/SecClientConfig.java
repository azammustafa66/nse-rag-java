package nserag.apiservice.config;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import java.time.Duration;

/** Creates the shared SEC client, including its user agent and per-process rate limit. */
@Configuration
public class SecClientConfig {
    @Bean(destroyMethod = "close")
    CloseableHttpClient secHttpClient(SecProperties props) {
        var connection = ConnectionConfig.custom().setConnectTimeout(Timeout.of(props.connectTimeout()))
                .setSocketTimeout(Timeout.of(props.readTimeout())).build();
        // Redirects are handled by FetchService so each target can be validated.
        return HttpClients.custom().setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
                .setDefaultConnectionConfig(connection).build()).disableRedirectHandling().build();
    }

    @Bean
    RestClient secRestClient(SecProperties props, CloseableHttpClient secHttpClient) {
        var config = RateLimiterConfig.custom().limitForPeriod(5).limitRefreshPeriod(Duration.ofSeconds(1))
                .timeoutDuration(Duration.ofSeconds(30)).build();
        var limiter = RateLimiter.of("sec", config);
        return RestClient.builder().requestFactory(new HttpComponentsClientHttpRequestFactory(secHttpClient))
                .requestInterceptor((request, body, execution) -> {
                    if (props.userAgent() == null || props.userAgent().isBlank())
                        throw new IllegalStateException("Set SEC_USER_AGENT to your name and contact email");
                    RateLimiter.waitForPermission(limiter);
                    request.getHeaders().set("User-Agent", props.userAgent());
                    return execution.execute(request, body);
                }).build();
    }
}
