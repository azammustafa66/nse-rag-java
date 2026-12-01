package nserag.fetchservice.dto;

import java.time.LocalDateTime;

public record AnnualReport(
        String companyName,
        String symbol,
        String filingId,
        int fromYear,
        int toYear,
        String financialYear,
        String submissionType,
        LocalDateTime publishedAt, // null when NSE sends "-"
        String url
) {
}
