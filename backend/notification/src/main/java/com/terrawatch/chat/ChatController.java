package com.terrawatch.chat;

import java.util.List;
import java.util.UUID;

import com.terrawatch.live.LiveUser;
import com.terrawatch.security.CurrentUser;
import com.terrawatch.security.UserToken;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.bson.types.ObjectId;

import org.springframework.http.HttpStatus;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Messages are sent with a normal request, because the sender needs a clear answer:
 * stored, refused or try again. The live connection only delivers them. Typing needs no
 * answer, so it uses the live connection in both directions.
 */
@Controller
class ChatController {

	private final ChatService service;

	ChatController(ChatService service) {
		this.service = service;
	}

	@GetMapping("/api/v1/alerts/{id}/messages")
	@ResponseBody
	List<ChatResponse> list(UserToken token, @PathVariable long id, @RequestParam(required = false) ObjectId before) {
		return this.service.find(token, id, before);
	}

	@PostMapping("/api/v1/alerts/{id}/messages")
	@ResponseStatus(HttpStatus.CREATED)
	@ResponseBody
	ChatResponse post(CurrentUser user, UserToken token, @PathVariable long id, @Valid @RequestBody NewMessage message) {
		return this.service.post(user, token, id, message.clientId().toString(), message.text());
	}

	@MessageMapping("/alerts/{id}/typing")
	void typing(LiveUser user, @DestinationVariable long id) {
		this.service.typing(user, id);
	}

	record NewMessage(@NotNull UUID clientId, @NotBlank @Size(max = 1000) String text) {
	}

}
