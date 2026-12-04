package nserag.apiservice.jobs;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Requests one non-amended annual filing per year in an inclusive range of up to ten years. */
public record AnswerJobRequest(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9.-]{1,20}") String symbol,
        @NotNull Integer fromFiscalYear,
        @NotNull Integer toFiscalYear) {
    @AssertTrue(message = "Select an inclusive range of at most 10 years between 1900 and 2100")
    public boolean isRangeValid() {
        return fromFiscalYear != null && toFiscalYear != null && fromFiscalYear >= 1900
                && toFiscalYear <= 2100 && fromFiscalYear <= toFiscalYear && toFiscalYear - fromFiscalYear < 10;
    }
}
