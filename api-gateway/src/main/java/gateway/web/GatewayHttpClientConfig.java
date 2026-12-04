package gateway.web;

import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;

/** Configures bounded gateway connections without retrying client requests. */
@Configuration
class GatewayHttpClientConfig {

    @Bean(destroyMethod = "close")
    CloseableHttpClient gatewayHttpClient() {
        var connection = ConnectionConfig.custom()
                .setConnectTimeout(Timeout.ofSeconds(5))
                .setSocketTimeout(Timeout.ofSeconds(180)).build();
        return HttpClients.custom()
                .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
                        .setDefaultConnectionConfig(connection).setMaxConnTotal(100).setMaxConnPerRoute(50).build())
                .setDefaultRequestConfig(RequestConfig.custom().setResponseTimeout(Timeout.ofSeconds(180)).build())
                // Forward redirects to the caller and avoid replaying non-idempotent POSTs.
                .disableRedirectHandling().disableAutomaticRetries().build();
    }

    @Bean
    ClientHttpRequestFactory gatewayRequestFactory(CloseableHttpClient gatewayHttpClient) {
        return new HttpComponentsClientHttpRequestFactory(gatewayHttpClient);
    }
}
