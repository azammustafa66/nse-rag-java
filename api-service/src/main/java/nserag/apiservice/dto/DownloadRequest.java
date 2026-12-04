package nserag.apiservice.dto;

import java.time.OffsetDateTime;
import jakarta.validation.constraints.NotBlank;

public record DownloadRequest(@NotBlank String url, @NotBlank String symbol,
                              @NotBlank String fiscalYear, String filingId,
                              OffsetDateTime publishedAt) {}
