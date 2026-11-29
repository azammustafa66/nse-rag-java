package nserag.fetchservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

    @Bean
    public RestClient restClient() {
        return RestClient.builder()
                .baseUrl("https://www.nseindia.com")
                .defaultHeader("User-Agent", "IndianFilingsResearch/0.1")
                .build();
    }
}
