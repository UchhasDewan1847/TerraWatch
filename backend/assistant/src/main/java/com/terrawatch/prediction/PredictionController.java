package com.terrawatch.prediction;

import com.terrawatch.coreclient.CoreClient;
import com.terrawatch.security.UserToken;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class PredictionController {

	private final PredictionService service;

	private final CoreClient core;

	PredictionController(PredictionService service, CoreClient core) {
		this.service = service;
		this.core = core;
	}

	@GetMapping("/api/v1/sites/{id}/prediction")
	PredictionResponse prediction(UserToken token, @PathVariable long id) {
		if (!this.core.canSeeSite(token, id)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Site " + id + " not found");
		}
		return this.service.find(id);
	}

}
