package nserag.fetchservice.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;

@ConfigurationProperties(prefix = "nse")
@Validated
public record NSEProperties(
        @NotBlank String baseUrl,
        @NotBlank String userAgent,
        @NotNull Path storageDir,
        @NotEmpty Set<String> allowedHosts,
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout
        ) {
}
