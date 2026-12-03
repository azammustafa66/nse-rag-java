package nserag.queryservice.ask;

import jakarta.validation.constraints.NotBlank;

public record AskRequest(
		@NotBlank String docId,
		@NotBlank String question) {}