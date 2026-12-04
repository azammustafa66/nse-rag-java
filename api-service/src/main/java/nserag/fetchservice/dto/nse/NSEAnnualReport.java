package nserag.fetchservice.dto.nse;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;


@JsonIgnoreProperties(ignoreUnknown = true)
public record NSEAnnualReport(
        String companyName,
        String fromYr,
        String toYr,
        @JsonProperty("submission_type") String submissionType,
        String disseminationDateTime,
        @JsonProperty("fileName") String url
) {
}
