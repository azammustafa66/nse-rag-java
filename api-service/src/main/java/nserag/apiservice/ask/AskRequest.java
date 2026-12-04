package nserag.apiservice.ask;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.AssertTrue;

/** Selects prepared documents, a direct document ID, or catalogue filings for a question. */
public record AskRequest(
		String symbol,
		String fiscalYear,
		Integer fromFiscalYear,
		Integer toFiscalYear,
		@NotBlank String question,
		String docId,
		String jobId) {
	@AssertTrue(message = "Provide docId or symbol")
	public boolean isDocumentSpecified() {
		return (jobId != null && !jobId.isBlank()) || (docId != null && !docId.isBlank())
				|| (symbol != null && !symbol.isBlank());
	}
	@AssertTrue(message = "jobId cannot be combined with symbol, docId, or fiscal years")
	public boolean isJobSelectionValid() {
		return jobId == null || jobId.isBlank() || ((symbol == null || symbol.isBlank())
				&& (docId == null || docId.isBlank()) && (fiscalYear == null || fiscalYear.isBlank())
				&& fromFiscalYear == null && toFiscalYear == null);
	}
	@AssertTrue(message = "Provide both fiscal-year range bounds, from 1900 to 2100, in ascending order; do not combine with fiscalYear or docId")
	public boolean isYearRangeValid() {
		if (fromFiscalYear == null && toFiscalYear == null) return true;
		return fromFiscalYear != null && toFiscalYear != null
				&& fromFiscalYear >= 1900 && toFiscalYear <= 2100
				&& fromFiscalYear <= toFiscalYear && toFiscalYear - fromFiscalYear < 50
				&& (fiscalYear == null || fiscalYear.isBlank()) && (docId == null || docId.isBlank());
	}
}
