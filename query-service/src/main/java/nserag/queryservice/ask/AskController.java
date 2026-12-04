package nserag.queryservice.ask;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AskController {

	private final AnswerService answers;

	@PostMapping("/ask")
	public AskResponse ask(@Valid @RequestBody AskRequest request) {
		return answers.answer(request);
	}
}