package nserag.apiservice.dto.sec;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SecTicker(@JsonProperty("cik_str") long cik, String ticker, String title) {}
