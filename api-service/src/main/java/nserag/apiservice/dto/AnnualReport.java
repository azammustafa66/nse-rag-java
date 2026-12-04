package nserag.apiservice.dto;

import java.time.LocalDate;

/** An SEC annual filing; fiscalYear is unknown when the SEC omits reportDate. */
public record AnnualReport(String companyName, String symbol, long cik, String form,
                           String accessionNumber, LocalDate filingDate, LocalDate reportDate,
                           String fiscalYear, String primaryDocument, String url) {}
