package nserag.fetchservice;

import nserag.fetchservice.config.NSEProperties;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
@ConfigurationPropertiesScan
public class FetchServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(FetchServiceApplication.class, args);
    }
}