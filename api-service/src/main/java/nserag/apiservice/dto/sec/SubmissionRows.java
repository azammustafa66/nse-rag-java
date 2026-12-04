package nserag.apiservice.dto.sec;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/** SEC submissions represent filings as parallel arrays, one value per row. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SubmissionRows(List<String> form, List<String> filingDate, List<String> reportDate,
                             List<String> accessionNumber, List<String> primaryDocument) {}
