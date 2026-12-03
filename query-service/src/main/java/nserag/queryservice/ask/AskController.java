package nserag.queryservice.ask;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AskController {

	private final AnswerService answers;

	AskController(AnswerService answers) {
		this.answers = answers;
	}

	@PostMapping("/ask")
	public AskResponse ask(@Valid @RequestBody AskRequest request) {
		return answers.answer(request);
	}
}