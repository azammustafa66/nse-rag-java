package nserag.apiservice.dto;

import java.time.OffsetDateTime;
import jakarta.validation.constraints.NotBlank;

/** Caller-supplied SEC archive URL and catalogue metadata for a direct download. */
public record DownloadRequest(@NotBlank String url, @NotBlank String symbol,
                              @NotBlank String fiscalYear, String filingId,
                              OffsetDateTime publishedAt) {}
