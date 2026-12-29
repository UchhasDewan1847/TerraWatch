package com.terrawatch.hazards;

import com.terrawatch.audit.Audited;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** For platform admins only, see SecurityConfig. */
@RestController
class EarthquakeAdminController {

	private final EarthquakeStoreReader reader;

	EarthquakeAdminController(EarthquakeStoreReader reader) {
		this.reader = reader;
	}

	@PostMapping("/api/v1/admin/earthquakes/replay")
	@ResponseStatus(HttpStatus.ACCEPTED)
	@Audited(action = "EARTHQUAKES_REPLAYED", target = "null")
	void replay() {
		this.reader.replay();
	}

}
