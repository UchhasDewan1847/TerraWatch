package com.terrawatch.risk;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.stream.IntStream;

import com.terrawatch.messages.WeatherHour;
import com.terrawatch.security.CurrentUser;
import com.terrawatch.sites.SiteDirectory;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Pretends a heatwave is coming, so alerts can be tried in any season. Local only. The
 * next real forecast replaces it.
 */
@RestController
@Profile("local")
class DemoHeatController {

	private final RiskService risks;

	private final SiteDirectory sites;

	private final Clock clock;

	DemoHeatController(RiskService risks, SiteDirectory sites, Clock clock) {
		this.risks = risks;
		this.sites = sites;
		this.clock = clock;
	}

	@PostMapping("/api/v1/demo/sites/{id}/heat")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@PreAuthorize("hasAnyRole('SAFETY_MANAGER', 'COMPANY_ADMIN')")
	void simulate(CurrentUser user, @PathVariable long id) {
		this.sites.findVisible(user, id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		Instant thisHour = this.clock.instant().truncatedTo(ChronoUnit.HOURS);
		this.risks.record(id, IntStream.range(0, 48).mapToObj((i) -> {
			boolean hot = i >= 1 && i <= 5;
			return new WeatherHour(thisHour.plus(Duration.ofHours(i)), hot ? 38 : 26, 50);
		}).toList());
	}

}
