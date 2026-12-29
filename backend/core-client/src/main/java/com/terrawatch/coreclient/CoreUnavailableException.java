package com.terrawatch.coreclient;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** The core service is down, slow or broken. Reaches the browser as a clear 503. */
public class CoreUnavailableException extends ResponseStatusException {

	CoreUnavailableException(Throwable cause) {
		super(HttpStatus.SERVICE_UNAVAILABLE,
				"This part of TerraWatch is not available right now. Please try again soon.", cause);
	}

}
