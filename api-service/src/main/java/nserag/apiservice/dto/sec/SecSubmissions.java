package nserag.apiservice.dto.sec;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SecSubmissions(String name, Filings filings) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Filings(SubmissionRows recent, List<HistoryFile> files) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record HistoryFile(String name, String filingFrom, String filingTo) {}
}
