package nserag.apiservice.ask;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.ResponseEntity;

@RestController
@RequiredArgsConstructor
public class AskController {

	private final AnswerService answers;

	@PostMapping("/ask")
	public ResponseEntity<?> ask(@Valid @RequestBody AskRequest request) {
		return answers.answer(request);
	}
}
