package nserag.fetchservice.config;

import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class NSEClientConfig {

    @Bean(destroyMethod = "close")
    public CloseableHttpClient nseHttpClient(NSEProperties props) {
        ConnectionConfig config = ConnectionConfig.custom()
                .setConnectTimeout(Timeout.of(props.connectTimeout()))
                .setSocketTimeout(Timeout.of(props.readTimeout()))
                .build();
        var connectionManager = PoolingHttpClientConnectionManagerBuilder.create()
                .setDefaultConnectionConfig(config)
                .build();

        return HttpClients.custom()
                .setConnectionManager(connectionManager)
                .disableRedirectHandling()
                .build();
    }

    @Bean
    public RestClient nseRestClient(NSEProperties props, CloseableHttpClient nseHttpClient) {
        return RestClient.builder()
                .baseUrl(props.baseUrl())
                .defaultHeader("User-Agent", props.userAgent())
                .requestFactory(new HttpComponentsClientHttpRequestFactory(nseHttpClient))
                .build();
    }
}
