package com.terrawatch.gateway;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** What people get while a service does not answer. The circuit breakers lead here. */
@RestController
class UnavailableController {

	@RequestMapping("/unavailable/{part}")
	@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
	ProblemDetail unavailable(@PathVariable String part) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, switch (part) {
			case "assistant" -> "The assistant is not available right now. Alerts and everything else still work.";
			case "notification" -> "Chat is not available right now. Alerts and emails still work.";
			default -> "TerraWatch is not available right now. Please try again soon.";
		});
	}

}
