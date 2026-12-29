package com.terrawatch.assistant;

import com.terrawatch.coreclient.CoreClient;
import com.terrawatch.ml.MlUnavailableException;
import com.terrawatch.security.CurrentUser;
import com.terrawatch.security.UserToken;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class AssistantController {

	private final QuestionService questions;

	private final AlertMessages messages;

	private final CoreClient core;

	AssistantController(QuestionService questions, AlertMessages messages, CoreClient core) {
		this.questions = questions;
		this.messages = messages;
		this.core = core;
	}

	@PostMapping("/api/v1/questions")
	Answer ask(CurrentUser user, @Valid @RequestBody Question question) {
		try {
			return this.questions.ask(user, question.text().strip());
		}
		catch (MlUnavailableException ex) {
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
					"The search is not available right now. Please try again soon.", ex);
		}
	}

	@GetMapping("/api/v1/alerts/{id}/message")
	AlertMessage message(UserToken token, @PathVariable long id) {
		return this.core.findAlert(token, id)
			.map((alert) -> this.messages.find(alert.facts()))
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Alert " + id + " not found"));
	}

	record Question(@NotBlank @Size(max = 500) String text) {
	}

}
