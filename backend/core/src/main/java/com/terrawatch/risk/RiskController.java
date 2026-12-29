package com.terrawatch.risk;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.terrawatch.security.CurrentUser;
import com.terrawatch.sites.SiteDirectory;
import com.terrawatch.sites.SiteInfo;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class RiskController {

	private final RiskService service;

	private final SiteDirectory sites;

	private final Clock clock;

	RiskController(RiskService service, SiteDirectory sites, Clock clock) {
		this.clock = clock;
		this.service = service;
		this.sites = sites;
	}

	@GetMapping("/api/v1/sites/{id}/risk")
	List<HourlyRisk> next24Hours(CurrentUser user, @PathVariable long id) {
		this.sites.findVisible(user, id)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Site " + id + " not found"));
		return withoutPast(this.service.findOutlook(id));
	}

	/** All sites in one answer, because a company can have hundreds. */
	@GetMapping("/api/v1/sites/risk")
	Map<Long, List<HourlyRisk>> next24Hours(CurrentUser user) {
		List<Long> ids = this.sites.findVisible(user).stream().map(SiteInfo::id).toList();
		return this.service.findOutlooks(ids);
	}

	private List<HourlyRisk> withoutPast(List<HourlyRisk> hours) {
		// The cached list can be a few minutes old, so an hour may just have ended
		Instant now = this.clock.instant();
		return hours.stream()
			.filter((hour) -> hour.hour().plus(Duration.ofHours(1)).isAfter(now))
			.toList();
	}

}
